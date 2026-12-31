package org.example.repository;

import org.example.entity.ProbeResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ProbeResultRepository extends JpaRepository<ProbeResultEntity, UUID> {
    boolean existsByEventId(UUID eventId);
}
