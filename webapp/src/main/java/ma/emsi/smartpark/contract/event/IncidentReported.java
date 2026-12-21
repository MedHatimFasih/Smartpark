package ma.emsi.smartpark.contract.event;

import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;

/**
 * Événement CDI émis par M3 à la création d'un incident (signalé par M3, M4 ou M7).
 * Observé par M9 gestionnaire après le commit, pour alerter les gestionnaires du parking.
 */
public record IncidentReported(
        long incidentId,
        long parkingId,
        NotificationType type,
        AlertSeverity severity,
        String title,
        String message) {
}
