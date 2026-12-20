package ma.emsi.smartpark.notification.driver.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.notification.driver.model.Notification;
import ma.emsi.smartpark.notification.driver.repository.NotificationRepository;

/** Enregistre une notification dans sa propre transaction, sauf si l'utilisateur a coupé ce type. */
@ApplicationScoped
public class NotificationStore {

    @Inject
    private NotificationRepository notifications;

    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public Optional<Notification> save(long userId, NotificationType type, String title, String message) {
        if (notifications.isMuted(userId, type)) {
            return Optional.empty();
        }
        Notification notification = new Notification(userId, type, title, message);
        notifications.add(notification);
        return Optional.of(notification);
    }
}
