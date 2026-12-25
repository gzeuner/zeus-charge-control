package de.zeus.power.service;

import de.zeus.power.entity.EnergyHistorySample;
import de.zeus.power.model.BatteryStatusResponse;
import de.zeus.power.repository.EnergyHistoryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Service
public class EnergyHistoryService {
    public static final long RETENTION_MILLIS = Duration.ofHours(120).toMillis();

    private final EnergyHistoryRepository repository;
    private final BatteryManagementService battery;
    private final Clock clock;

    @Autowired
    public EnergyHistoryService(EnergyHistoryRepository repository, BatteryManagementService battery) {
        this(repository, battery, Clock.systemUTC());
    }

    EnergyHistoryService(EnergyHistoryRepository repository, BatteryManagementService battery, Clock clock) {
        this.repository = repository;
        this.battery = battery;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        sampleNow();
    }

    @Scheduled(fixedDelayString = "${history.sample.interval.ms:300000}",
            initialDelayString = "${history.sample.interval.ms:300000}")
    public void sampleNow() {
        long now = clock.millis();
        repository.deleteOlderThan(now - RETENTION_MILLIS);
        BatteryStatusResponse status = battery.getCurrentBatteryStatus();
        if (status == null) return;

        int gridFlow = status.getGridFeedInW();
        int batteryPower = Math.abs(status.getPacTotalW());
        repository.save(new EnergyHistorySample(
                now,
                Math.max(0, status.getProductionW()),
                Math.max(0, -gridFlow),
                Math.max(0, gridFlow),
                status.isBatteryCharging() ? batteryPower : 0,
                status.isBatteryDischarging() ? batteryPower : 0,
                Math.max(0, Math.min(100, status.getRsoc())),
                status.isFlowGridBattery(),
                status.isFlowProductionBattery()
        ));
    }

    public List<EnergyHistorySample> between(long from, long to) {
        long now = clock.millis();
        long start = Math.max(from, now - RETENTION_MILLIS);
        long end = Math.min(to, now + 1);
        if (start >= end || to <= from || to - from > RETENTION_MILLIS) {
            throw new IllegalArgumentException("Invalid history range");
        }
        return repository.findByTimestampMillisGreaterThanEqualAndTimestampMillisLessThanOrderByTimestampMillisAsc(
                start, end);
    }
}