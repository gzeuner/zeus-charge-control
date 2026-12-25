package de.zeus.power.repository;

import de.zeus.power.entity.EnergyHistorySample;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface EnergyHistoryRepository extends JpaRepository<EnergyHistorySample, Long> {
    List<EnergyHistorySample> findByTimestampMillisGreaterThanEqualAndTimestampMillisLessThanOrderByTimestampMillisAsc(
            long from, long to);

    @Modifying
    @Transactional
    @Query("delete from EnergyHistorySample sample where sample.timestampMillis < :cutoff")
    int deleteOlderThan(@Param("cutoff") long cutoff);
}