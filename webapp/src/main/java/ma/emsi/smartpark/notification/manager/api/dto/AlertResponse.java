package ma.emsi.smartpark.notification.manager.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;

/** Alerte renvoyée par l'API. */
public record AlertResponse(long id, Long parkingId, Long incidentId, NotificationType type, AlertSeverity severity,
                            String title, String message, boolean read, LocalDateTime createdAt) {

    public static AlertResponse of(ManagerAlert a) {
        return new AlertResponse(a.getId(), a.getParkingId(), a.getIncidentId(), a.getType(), a.getSeverity(), a.getTitle(),
                a.getMessage(), a.isRead(), a.getCreatedAt());
    }
}
