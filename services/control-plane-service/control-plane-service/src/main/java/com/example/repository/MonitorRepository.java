package com.example.repository;

import com.example.entity.Monitor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
@Repository
public interface MonitorRepository extends JpaRepository<Monitor, UUID> {
    List<Monitor> findAllByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    Optional<Monitor> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    boolean existsByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
