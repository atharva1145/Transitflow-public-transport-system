package com.transitflow.service;

import com.transitflow.domain.PassengerAlertSubscription;
import com.transitflow.domain.PassengerNotification;
import com.transitflow.dto.SubscriptionCreateRequest;
import com.transitflow.repository.PassengerAlertSubscriptionRepository;
import com.transitflow.repository.PassengerNotificationRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {

    private final PassengerAlertSubscriptionRepository subscriptionRepository;
    private final PassengerNotificationRepository notificationRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationService(
            PassengerAlertSubscriptionRepository subscriptionRepository,
            PassengerNotificationRepository notificationRepository,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.notificationRepository = notificationRepository;
        this.messagingTemplate = messagingTemplate;
    }

    public PassengerAlertSubscription createSubscription(SubscriptionCreateRequest request) {
        PassengerAlertSubscription sub = new PassengerAlertSubscription();
        sub.setPassengerName(request.passengerName());
        sub.setChannel(request.channel() != null && !request.channel().isBlank() ? request.channel() : "WEB_PUSH");
        sub.setRouteId(request.routeId());
        sub.setStopId(request.stopId());
        sub.setNotifyMinutesBefore(request.notifyMinutesBefore() != null ? request.notifyMinutesBefore() : 5);
        sub.setNotifyOnDelay(request.notifyOnDelay() == null || request.notifyOnDelay());
        sub.setNotifyOnOvercrowding(request.notifyOnOvercrowding() == null || request.notifyOnOvercrowding());
        sub.setActive(true);
        PassengerAlertSubscription saved = subscriptionRepository.save(sub);

        emitNotification(
                saved.getId(),
                saved.getRouteId(),
                saved.getStopId(),
                null,
                "Alert Subscription Active",
                String.format("%s subscribed via %s (%d min arrival threshold).",
                        saved.getPassengerName(), saved.getChannel(), saved.getNotifyMinutesBefore()),
                "INFO",
                "SUBSCRIPTION"
        );
        return saved;
    }

    public List<PassengerAlertSubscription> getActiveSubscriptions() {
        return subscriptionRepository.findByActiveTrue();
    }

    public void deleteSubscription(Long id) {
        subscriptionRepository.findById(id).ifPresent(sub -> {
            sub.setActive(false);
            subscriptionRepository.save(sub);
        });
    }

    public PassengerNotification emitNotification(
            Long subscriptionId,
            Long routeId,
            Long stopId,
            Long vehicleId,
            String title,
            String message,
            String severity,
            String category
    ) {
        PassengerNotification notification = new PassengerNotification();
        notification.setSubscriptionId(subscriptionId);
        notification.setRouteId(routeId);
        notification.setStopId(stopId);
        notification.setVehicleId(vehicleId);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setSeverity(severity);
        notification.setCategory(category);
        notification.setCreatedAt(Instant.now());

        PassengerNotification saved = notificationRepository.save(notification);
        messagingTemplate.convertAndSend("/topic/notifications", saved);
        return saved;
    }

    public List<PassengerNotification> getRecentNotifications() {
        return notificationRepository.findTop50ByOrderByCreatedAtDesc();
    }

    public void markAllRead() {
        List<PassengerNotification> all = notificationRepository.findTop50ByOrderByCreatedAtDesc();
        all.forEach(n -> n.setReadFlag(true));
        notificationRepository.saveAll(all);
    }
}
