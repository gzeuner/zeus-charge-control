package de.zeus.power.ui;

import de.zeus.power.entity.EnergyHistorySample;
import de.zeus.power.repository.EnergyHistoryRepository;
import de.zeus.power.service.EnergyHistoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(classes = UiTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:history-test", "spring.jpa.hibernate.ddl-auto=create-drop" })
@AutoConfigureMockMvc
class EnergyHistoryIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired EnergyHistoryRepository repository;
    @Autowired EnergyHistoryService history;
    @Autowired UiTestApplication.TestState state;

    @BeforeEach
    void reset() {
        state.reset();
        repository.deleteAll();
    }

    @Test
    void recordsAndReturnsRealSamples() throws Exception {
        history.sampleNow();
        long now = System.currentTimeMillis();

        mvc.perform(get("/api/energy-history")
                        .param("from", Long.toString(now - Duration.ofHours(1).toMillis()))
                        .param("to", Long.toString(now + 1000)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productionW").value(3200))
                .andExpect(jsonPath("$[0].batteryChargeW").value(2040))
                .andExpect(jsonPath("$[0].stateOfCharge").value(64));
    }

    @Test
    void removesOldSamplesAndRejectsRangesLongerThanFiveDays() throws Exception {
        long now = System.currentTimeMillis();
        repository.save(new EnergyHistorySample(now - Duration.ofHours(121).toMillis(),
                1, 0, 0, 0, 0, 50, false, false));
        history.sampleNow();
        assertThat(repository.count()).isEqualTo(1);

        mvc.perform(get("/api/energy-history")
                        .param("from", Long.toString(now - Duration.ofHours(121).toMillis()))
                        .param("to", Long.toString(now)))
                .andExpect(status().isBadRequest());
    }
}