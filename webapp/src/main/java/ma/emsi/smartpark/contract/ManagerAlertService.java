package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;

/**
 * Alertes envoyées aux gestionnaires d'un parking.
 * Fourni par M9 gestionnaire (Idriss), utilisé par M3, M4, M7.
 */
public interface ManagerAlertService {

    /**
     * Alerte les gestionnaires du parking, selon les réglages (activation, délai anti-rafale).
     * incidentId peut être null. Renvoie le nombre de gestionnaires alertés.
     */
    int alert(long parkingId, Long incidentId, NotificationType type, AlertSeverity severity, String title, String message);
}
