package com.transitflow.repository;

import com.transitflow.domain.PassengerAlertSubscription;
import com.transitflow.domain.PassengerNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PassengerAlertSubscriptionRepository extends JpaRepository<PassengerAlertSubscription, Long> {
    List<PassengerAlertSubscription> findByActiveTrue();
}
