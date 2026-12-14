package com.transitflow.controller;

import com.transitflow.domain.PassengerAlertSubscription;
import com.transitflow.domain.PassengerNotification;
import com.transitflow.dto.SubscriptionCreateRequest;
import com.transitflow.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping("/notifications")
    public List<PassengerNotification> getNotifications() {
        return notificationService.getRecentNotifications();
    }

    @PostMapping("/notifications/read-all")
    public Map<String, Object> markAllRead() {
        notificationService.markAllRead();
        return Map.of("status", "ok");
    }

    @GetMapping("/subscriptions")
    public List<PassengerAlertSubscription> listSubscriptions() {
        return notificationService.getActiveSubscriptions();
    }

    @PostMapping("/subscriptions")
    public PassengerAlertSubscription subscribe(@Valid @RequestBody SubscriptionCreateRequest request) {
        return notificationService.createSubscription(request);
    }

    @DeleteMapping("/subscriptions/{id}")
    public Map<String, Object> unsubscribe(@PathVariable Long id) {
        notificationService.deleteSubscription(id);
        return Map.of("status", "removed", "id", id);
    }
}
