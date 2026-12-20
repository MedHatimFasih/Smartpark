package ma.emsi.smartpark.notification.driver.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.notification.driver.model.Notification;
import ma.emsi.smartpark.notification.driver.repository.NotificationRepository;

/** Centre de notifications du compte connecté : liste, lu / non lu, préférences. */
@ApplicationScoped
public class DriverNotificationService {

    /** Types qu'un conducteur reçoit, et donc qu'il peut couper. */
    public static final Set<NotificationType> DRIVER_TYPES = EnumSet.of(
            NotificationType.RESERVATION_CONFIRMED, NotificationType.RESERVATION_REMINDER,
            NotificationType.PAYMENT_SUCCEEDED, NotificationType.PAYMENT_FAILED, NotificationType.FAVORITE_AVAILABLE);

    // shortcut: les 100 dernières seulement, sans pagination ; paginer si un compte en reçoit beaucoup plus
    static final int LIST_SIZE = 100;

    @Inject
    private NotificationRepository notifications;

    @Inject
    private UserContext userContext;

    public List<Notification> latest() {
        return notifications.findLatest(userContext.currentUserId(), LIST_SIZE);
    }

    public long unreadCount() {
        return notifications.countUnread(userContext.currentUserId());
    }

    @Transactional
    public void markRead(long notificationId) {
        long userId = userContext.currentUserId();
        notifications.findById(notificationId)
                .filter(n -> n.getUserId() == userId)
                .orElseThrow(() -> new BusinessException(404, "NOT_FOUND", "Notification introuvable"))
                .markRead();
    }

    @Transactional
    public void markAllRead() {
        notifications.markAllRead(userContext.currentUserId());
    }

    /** Types reçus par le conducteur (ceux qu'il n'a pas coupés). */
    public Set<NotificationType> enabledTypes() {
        long userId = requireDriver();
        Set<NotificationType> enabled = EnumSet.copyOf(DRIVER_TYPES);
        enabled.removeAll(notifications.mutedTypes(userId));
        return enabled;
    }

    @Transactional
    public void setEnabled(NotificationType type, boolean enabled) {
        long userId = requireDriver();
        if (type == null || !DRIVER_TYPES.contains(type)) {
            throw new BusinessException(400, "VALIDATION", "Type de notification inconnu");
        }
        if (enabled) {
            notifications.unmute(userId, type);
        } else {
            notifications.mute(userId, type);
        }
    }

    private long requireDriver() {
        if (userContext.currentRole() != RoleName.DRIVER) {
            throw new BusinessException(403, "FORBIDDEN", "Réservé aux conducteurs");
        }
        return userContext.currentUserId();
    }
}
