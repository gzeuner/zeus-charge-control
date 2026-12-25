package de.zeus.power.service;

import de.zeus.power.entity.EnergyHistorySample;
import de.zeus.power.model.BatteryStatusResponse;
import de.zeus.power.repository.EnergyHistoryRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EnergyHistoryServiceTest {
    private static final long NOW = Instant.parse("2026-12-25T18:00:00Z").toEpochMilli();
    private final EnergyHistoryRepository repository = mock(EnergyHistoryRepository.class);
    private final BatteryManagementService battery = mock(BatteryManagementService.class);
    private final EnergyHistoryService history = new EnergyHistoryService(repository, battery,
            Clock.fixed(Instant.ofEpochMilli(NOW), ZoneOffset.UTC));

    @Test
    void recordsMeasuredFlowsAndPrunesBeforeSampling() {
        BatteryStatusResponse status = new BatteryStatusResponse();
        status.setProductionW(1800);
        status.setGridFeedInW(-450);
        status.setPacTotalW(250);
        status.setBatteryCharging(true);
        status.setFlowGridBattery(true);
        status.setFlowProductionBattery(true);
        status.setRsoc(75);
        when(battery.getCurrentBatteryStatus()).thenReturn(status);

        history.sampleNow();

        var sample = ArgumentCaptor.forClass(EnergyHistorySample.class);
        var order = inOrder(repository);
        order.verify(repository).deleteOlderThan(NOW - EnergyHistoryService.RETENTION_MILLIS);
        order.verify(repository).save(sample.capture());
        assertThat(sample.getValue().getTimestampMillis()).isEqualTo(NOW);
        assertThat(sample.getValue().getProductionW()).isEqualTo(1800);
        assertThat(sample.getValue().getGridImportW()).isEqualTo(450);
        assertThat(sample.getValue().getGridExportW()).isZero();
        assertThat(sample.getValue().getBatteryChargeW()).isEqualTo(250);
        assertThat(sample.getValue().getBatteryDischargeW()).isZero();
        assertThat(sample.getValue().getStateOfCharge()).isEqualTo(75);
        assertThat(sample.getValue().isGridToBattery()).isTrue();
        assertThat(sample.getValue().isProductionToBattery()).isTrue();
    }

    @Test
    void skipsMissingBatteryButStillCleansExpiredData() {
        history.sampleNow();
        verify(repository).deleteOlderThan(NOW - EnergyHistoryService.RETENTION_MILLIS);
        verify(repository, never()).save(any());
    }

    @Test
    void queryClampsToRetentionAndRejectsOversizedRanges() {
        long cutoff = NOW - EnergyHistoryService.RETENTION_MILLIS;
        var expected = new EnergyHistorySample(cutoff, 100, 0, 0, 0, 0, 50, false, false);
        when(repository.findByTimestampMillisGreaterThanEqualAndTimestampMillisLessThanOrderByTimestampMillisAsc(
                cutoff, NOW - 100)).thenReturn(List.of(expected));
        assertThat(history.between(cutoff - 100, NOW - 100)).containsExactly(expected);
        verify(repository).findByTimestampMillisGreaterThanEqualAndTimestampMillisLessThanOrderByTimestampMillisAsc(
                cutoff, NOW - 100);
        assertThatThrownBy(() -> history.between(cutoff - 1, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> history.between(NOW, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> history.between(cutoff - 1000, cutoff))
                .isInstanceOf(IllegalArgumentException.class);
    }
}