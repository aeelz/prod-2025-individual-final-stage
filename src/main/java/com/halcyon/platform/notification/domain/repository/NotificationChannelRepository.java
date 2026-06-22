package com.halcyon.platform.notification.domain.repository;

import com.halcyon.platform.notification.domain.model.NotificationChannel;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationChannelRepository extends JpaRepository<NotificationChannel, UUID> {}
