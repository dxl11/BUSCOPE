package com.buscope.storage.repository;

import com.buscope.storage.model.Scenario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ScenarioRepository extends JpaRepository<Scenario, Long> {

    List<Scenario> findByStatus(Scenario.ScenarioStatus status);
}
