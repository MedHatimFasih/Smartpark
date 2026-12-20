package ma.emsi.smartpark.notification.driver.service;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Tâches planifiées de M9, chaque minute. Singleton : deux passages ne se chevauchent jamais. */
@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class NotificationJobs {

    private static final Logger LOG = Logger.getLogger(NotificationJobs.class.getName());

    @Inject
    private ReminderService reminders;

    @Inject
    private FavoriteParkingService favorites;

    @Schedule(minute = "*", hour = "*", persistent = false)
    public void everyMinute() {
        // Chaque tâche a sa transaction : l'échec de l'une ne bloque pas l'autre
        try {
            reminders.sendDueReminders();
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Rappels d'expiration en échec", e);
        }
        try {
            favorites.checkAvailability();
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Alertes des parkings favoris en échec", e);
        }
    }
}
