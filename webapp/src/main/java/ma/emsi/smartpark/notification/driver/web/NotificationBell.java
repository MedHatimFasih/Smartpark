package ma.emsi.smartpark.notification.driver.web;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.notification.driver.service.DriverNotificationService;

/** Cloche du bandeau : nombre de notifications non lues et canal WebSocket du conducteur. */
@Named
@RequestScoped
public class NotificationBell {

    @Inject
    private DriverNotificationService notifications;

    @Inject
    private UserContext userContext;

    private Long unread;

    /** Identifiant du canal WebSocket : seul ce compte reçoit ses notifications. */
    public Long getUserId() {
        return userContext.currentUserId();
    }

    public long getUnread() {
        if (unread == null) {
            unread = notifications.unreadCount();
        }
        return unread;
    }
}
