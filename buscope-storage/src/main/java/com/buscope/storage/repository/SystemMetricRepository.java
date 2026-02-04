package com.buscope.storage.repository;

import com.buscope.storage.model.SystemMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface SystemMetricRepository extends JpaRepository<SystemMetric, Long> {

    List<SystemMetric> findByExecutionId(Long executionId);

    @Query("SELECT s FROM SystemMetric s WHERE s.executionId = :executionId AND s.metricTime BETWEEN :startTime AND :endTime ORDER BY s.metricTime")
    List<SystemMetric> findByExecutionIdAndTimeRange(
            @Param("executionId") Long executionId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
