package org.example.repository;

import org.example.entity.IncidentEntity;
import org.example.entity.IncidentState;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface IncidentRepository extends JpaRepository<IncidentEntity, UUID> {
    Optional<IncidentEntity> findFirstByMonitorIdAndStateIn(UUID monitorId, Collection<IncidentState> states);
}
