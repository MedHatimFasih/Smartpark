package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.NotificationService;

/**
 * Notifications au conducteur via le contrat NotificationService (M9 conducteur, Ahmed).
 * Instance<> : M8 fonctionne même si l'implémentation n'est pas encore déployée ; un échec n'annule pas le paiement.
 */
@ApplicationScoped
public class DriverNotifier {

    private static final Logger LOG = Logger.getLogger(DriverNotifier.class.getName());

    @Inject
    private Instance<NotificationService> notifications;

    public void notify(long userId, NotificationType type, String title, String message) {
        if (!notifications.isResolvable()) {
            LOG.fine(() -> "NotificationService absent : notification « " + title + " » non envoyée");
            return;
        }
        try {
            notifications.get().notifyUser(userId, type, title, message);
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Notification au conducteur " + userId + " impossible", e);
        }
    }
}
