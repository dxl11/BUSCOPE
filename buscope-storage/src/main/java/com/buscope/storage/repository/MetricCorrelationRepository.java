package com.buscope.storage.repository;

import com.buscope.storage.model.MetricCorrelation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MetricCorrelationRepository extends JpaRepository<MetricCorrelation, Long> {

    List<MetricCorrelation> findByExecutionId(Long executionId);

    List<MetricCorrelation> findByRequestId(String requestId);

    List<MetricCorrelation> findByCorrelationType(MetricCorrelation.CorrelationType correlationType);
}
