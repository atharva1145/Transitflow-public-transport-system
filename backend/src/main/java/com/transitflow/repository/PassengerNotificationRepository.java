package com.transitflow.repository;

import com.transitflow.domain.PassengerNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PassengerNotificationRepository extends JpaRepository<PassengerNotification, Long> {
    List<PassengerNotification> findTop50ByOrderByCreatedAtDesc();
    long countByReadFlagFalse();
}
