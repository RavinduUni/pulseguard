package org.example.repository;

import org.example.entity.AlertChannelEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AlertChannelRepository extends JpaRepository<AlertChannelEntity, UUID> {
    List<AlertChannelEntity> findAllByWorkspaceIdAndEnabledTrue(UUID workspaceId);
}
