package com.buscope.storage.repository;

import com.buscope.storage.model.ApiMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ApiMetricRepository extends JpaRepository<ApiMetric, Long> {

    List<ApiMetric> findByExecutionId(Long executionId);

    List<ApiMetric> findByExecutionIdAndStepId(Long executionId, Long stepId);

    List<ApiMetric> findByRequestId(String requestId);

    @Query("SELECT a FROM ApiMetric a WHERE a.executionId = :executionId AND a.startTime BETWEEN :startTime AND :endTime")
    List<ApiMetric> findByExecutionIdAndTimeRange(
            @Param("executionId") Long executionId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
