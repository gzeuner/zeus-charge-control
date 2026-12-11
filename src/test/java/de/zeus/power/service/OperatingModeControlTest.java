package de.zeus.power.service;

import de.zeus.power.config.WebConfig;
import de.zeus.power.repository.ChargingScheduleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/** Real HTTP conversion, sequencing, readback and retries, with no connection to physical hardware. */
class OperatingModeControlTest {
    private static final String BASE = "http://battery.test/api/v2";
    private BatteryCommandService commands;
    private BatteryManagementService battery;
    private MockRestServiceServer server;

    @BeforeEach void setup() {
        commands = new BatteryCommandService(new WebConfig().restTemplateBuilder());
        ReflectionTestUtils.setField(commands, "url", BASE);
        ReflectionTestUtils.setField(commands, "authToken", "test-token");
        commands.init();
        server = MockRestServiceServer.createServer((RestTemplate) ReflectionTestUtils.getField(commands, "restTemplate"));
        battery = new BatteryManagementService(commands, mock(ChargingScheduleRepository.class));
        ReflectionTestUtils.setField(battery, "inverterMaxWattConfigured", 4600);
    }

    @Test void leavesOptimizationForManualOnceAndReturnsToSelfConsumption() {
        status("11"); neutral(); mode("1"); status("1"); charge(4600);
        status("1"); // Same target: check mode, no repeated setpoint.
        neutral(); status("1"); mode("2"); status("2");
        status("2"); // Idempotent handback: no repeated neutral or mode write.
        assertThat(battery.setChargeWatts(9000)).isTrue();
        assertThat(battery.setChargeWatts(4600)).isTrue();
        assertThat(battery.resetToAutomaticMode(true)).isTrue();
        assertThat(battery.resetToAutomaticMode(true)).isTrue();
        assertThat(battery.getLastSetpointW()).isZero();
        server.verify();
    }

    @Test void pauseUsesPersistentZeroInManualAndReappliesAfterExternalModeChange() {
        status("2"); neutral(); mode("1"); status("1"); charge(0);
        status("1");
        status("2"); neutral(); mode("1"); status("1"); charge(0);
        assertThat(battery.pauseWithTinySetpoint()).isTrue();
        assertThat(battery.pauseWithTinySetpoint()).isTrue();
        assertThat(battery.pauseWithTinySetpoint()).isTrue();
        server.verify();
    }

    @Test void failedModeWriteDoesNotSendChargeAndRecoversToAutomatic() {
        status("2"); neutral();
        server.expect(requestTo(BASE + "/configurations")).andRespond(withStatus(HttpStatus.FORBIDDEN));
        neutral(); status("2");
        assertThat(battery.setChargeWatts(4000)).isFalse();
        server.verify();
    }

    @Test void successfulWriteWithoutModeReadbackDoesNotClaimSuccess() {
        status("11"); neutral(); mode("1"); status("11");
        neutral(); status("11"); mode("2"); status("2");
        assertThat(battery.setChargeWatts(4000)).isFalse();
        server.verify();
    }

    @Test void failedSetpointRollsBackThePersistentManualMode() {
        status("2"); neutral(); mode("1"); status("1");
        server.expect(requestTo(BASE + "/setpoint/charge/4000")).andRespond(withServerError());
        neutral(); status("1"); mode("2"); status("2");
        assertThat(battery.setChargeWatts(4000)).isFalse();
        server.verify();
    }

    @Test void rejectedChargingAttemptRestoresAnExplicitManualPause() {
        status("1"); charge(0);
        status("1");
        server.expect(requestTo(BASE + "/setpoint/charge/4000")).andRespond(withServerError());
        charge(0); status("1");
        assertThat(battery.pauseWithTinySetpoint()).isTrue();
        battery.setManualIdleActive(true);
        assertThat(battery.setChargeWatts(4000)).isFalse();
        assertThat(battery.isManualIdleActive()).isTrue();
        assertThat(battery.getLastSetpointW()).isZero();
        server.verify();
    }

    @Test void pendingAutomaticHandbackBlocksChargingAndMonitorRetries() {
        neutral(); status("1");
        server.expect(requestTo(BASE + "/configurations")).andRespond(withServerError());
        server.expect(requestTo(BASE + "/setpoint/charge/0")).andRespond(withServerError());
        neutral(); status("1"); mode("2"); status("2");
        assertThat(battery.resetToAutomaticMode(true)).isFalse();
        assertThat(battery.setChargeWatts(4000)).isFalse();
        assertThat(battery.reconcileControl()).isTrue();
        assertThat(battery.getLastSetpointW()).isZero();
        server.verify();
    }

    @Test void restartClearsAnOrphanedPersistentManualCommand() {
        neutral(); status("1"); mode("2"); status("2");
        assertThat(battery.reconcileControl()).isTrue();
        assertThat(battery.isForcedChargingActive()).isFalse();
        server.verify();
    }

    @Test void rejectsUnsupportedModesAndMissingConfigurationLocally() {
        for (String value : java.util.List.of("10", "11", "3", "", "bogus"))
            assertThat(commands.setConfiguration("EM_OperatingMode", value).success()).isFalse();
        assertThat(commands.setConfiguration(null, "1").success()).isFalse();
        assertThat(commands.setConfiguration("", "1").success()).isFalse();
        server.verify();
    }

    @Test void manualZeroIsReplacedByDischargeAndStaleCallbacksCannotResume() {
        status("1"); charge(0);
        status("1");
        server.expect(requestTo(BASE + "/setpoint/discharge/2000")).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
        neutral(); status("1"); mode("2"); status("2");
        assertThat(battery.pauseWithTinySetpoint()).isTrue();
        assertThat(battery.setDischargeWatts(2000)).isTrue();
        long oldGeneration = battery.getControlGeneration();
        assertThat(battery.resetToAutomaticMode(true)).isTrue();
        assertThat(battery.scheduleHoldTick(oldGeneration)).isFalse();
        server.verify();
    }

    private void status(String mode) {
        server.expect(requestTo(BASE + "/status")).andExpect(header("Auth-Token", "test-token"))
                .andRespond(withSuccess("{\"RSOC\":50,\"OperatingMode\":\"" + mode + "\"}", MediaType.APPLICATION_JSON));
    }
    private void mode(String mode) {
        server.expect(requestTo(BASE + "/configurations")).andExpect(method(HttpMethod.PUT))
                .andExpect(header("Auth-Token", "test-token"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string("EM_OperatingMode=" + mode)).andRespond(withSuccess());
    }
    private void neutral() { charge(0); }
    private void charge(int watts) {
        server.expect(requestTo(BASE + "/setpoint/charge/" + watts)).andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.CREATED));
    }
}
