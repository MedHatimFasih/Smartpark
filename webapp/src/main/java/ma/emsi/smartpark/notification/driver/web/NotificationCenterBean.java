package ma.emsi.smartpark.notification.driver.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.notification.driver.model.Notification;
import ma.emsi.smartpark.notification.driver.service.DriverNotificationService;
import ma.emsi.smartpark.notification.driver.service.FavoriteParkingService;
import ma.emsi.smartpark.notification.driver.service.FavoriteParkingService.Favorite;

/** Page driver/notifications.xhtml : centre de notifications, préférences et parkings favoris. */
@Named
@ViewScoped
public class NotificationCenterBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Une case à cocher des préférences. */
    public static class Preference implements Serializable {
        private static final long serialVersionUID = 1L;
        private final NotificationType type;
        private boolean enabled;

        Preference(NotificationType type, boolean enabled) {
            this.type = type;
            this.enabled = enabled;
        }

        public NotificationType getType() {
            return type;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    @Inject
    private DriverNotificationService notifications;

    @Inject
    private FavoriteParkingService favoriteParkings;

    private List<Notification> latest;
    private List<Preference> preferences;
    private List<Favorite> favorites;

    @PostConstruct
    void load() {
        latest = notifications.latest();
        Set<NotificationType> enabled = notifications.enabledTypes();
        preferences = DriverNotificationService.DRIVER_TYPES.stream()
                .map(type -> new Preference(type, enabled.contains(type)))
                .toList();
        favorites = favoriteParkings.list();
    }

    public String markRead(long notificationId) {
        return run(() -> notifications.markRead(notificationId), null);
    }

    public String markAllRead() {
        return run(notifications::markAllRead, "Toutes les notifications sont lues.");
    }

    public String savePreferences() {
        return run(() -> preferences.forEach(p -> notifications.setEnabled(p.getType(), p.isEnabled())),
                "Préférences enregistrées.");
    }

    public String removeFavorite(long parkingId) {
        return run(() -> favoriteParkings.remove(parkingId), "Parking retiré des favoris.");
    }

    /** Action puis rechargement de la page (Post/Redirect/Get), avec le message de résultat. */
    private String run(Runnable action, String success) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            action.run();
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
        }
        if (success != null && faces.getMessageList().isEmpty()) {
            faces.addMessage(null, new FacesMessage(success));
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        return "/driver/notifications?faces-redirect=true";
    }

    public List<Notification> getNotifications() {
        return latest;
    }

    public List<Preference> getPreferences() {
        return preferences;
    }

    public List<Favorite> getFavorites() {
        return favorites;
    }
}
