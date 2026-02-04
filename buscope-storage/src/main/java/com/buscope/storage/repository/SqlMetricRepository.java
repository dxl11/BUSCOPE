package com.buscope.storage.repository;

import com.buscope.storage.model.SqlMetric;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface SqlMetricRepository extends JpaRepository<SqlMetric, Long> {

    List<SqlMetric> findByExecutionId(Long executionId);

    List<SqlMetric> findByRequestId(String requestId);

    List<SqlMetric> findBySqlHash(String sqlHash);

    @Query("SELECT s FROM SqlMetric s WHERE s.executionId = :executionId AND s.durationMs > :threshold ORDER BY s.durationMs DESC")
    List<SqlMetric> findSlowSqls(@Param("executionId") Long executionId, @Param("threshold") Integer threshold);

    @Query("SELECT s FROM SqlMetric s WHERE s.executionId = :executionId AND s.startTime BETWEEN :startTime AND :endTime")
    List<SqlMetric> findByExecutionIdAndTimeRange(
            @Param("executionId") Long executionId,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
