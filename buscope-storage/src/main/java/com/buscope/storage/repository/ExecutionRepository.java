package com.buscope.storage.repository;

import com.buscope.storage.model.Execution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ExecutionRepository extends JpaRepository<Execution, Long> {

    List<Execution> findByScenarioId(Long scenarioId);

    List<Execution> findByStatus(Execution.ExecutionStatus status);
}
