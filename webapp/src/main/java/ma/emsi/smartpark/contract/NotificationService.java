package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.NotificationType;

/**
 * Envoi de notifications.
 * Fourni par M9 (Ahmed), utilisé par tous les modules.
 */
public interface NotificationService {

    /** Enregistre et envoie une notification, sans bloquer l'appelant. */
    void notifyUser(long userId, NotificationType type, String title, String message);
}
