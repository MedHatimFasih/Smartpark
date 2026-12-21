package ma.emsi.smartpark.spot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.event.IncidentReported;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.repository.IncidentRepository;

/**
 * Création d'incidents (contrat IncidentService, utilisé par M4 et M7) et événement IncidentReported.
 * M9 l'observe après le commit : une alerte en échec ne peut plus annuler l'incident.
 * Un incident encore ouvert de même type sur la même place n'est pas recréé : pas de rafale d'alertes.
 */
@ApplicationScoped
@Transactional
public class IncidentServiceImpl implements IncidentService {

    @Inject
    private IncidentRepository incidents;

    @Inject
    private Event<IncidentReported> reported;

    @Inject
    private AccessGuard guard;

    @Override
    public long report(long parkingId, Long spotId, IncidentType type, String description) {
        return create(parkingId, spotId, null, null, type, description);
    }

    @Override
    public long reportForSensor(long parkingId, Long spotId, long sensorId, IncidentType type, String description) {
        return create(parkingId, spotId, sensorId, null, type, description);
    }

    /** Création commune aux deux méthodes du contrat et à la déclaration manuelle. */
    public long create(long parkingId, Long spotId, Long sensorId, Long reservationId, IncidentType type, String description) {
        if (type == null || description == null || description.isBlank()) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Type et description de l'incident obligatoires");
        }
        String text = description.trim().length() > 500 ? description.trim().substring(0, 500) : description.trim();
        if (spotId != null) {
            Optional<Incident> open = incidents.findOpen(spotId, type);
            if (open.isPresent()) {
                return open.get().getId();
            }
        }
        Incident incident = incidents.save(new Incident(parkingId, spotId, sensorId, reservationId, type, text,
                guard.currentUserIdOrNull()));
        reported.fire(new IncidentReported(incident.getId(), parkingId, notificationType(type), severity(type),
                title(type), text));
        return incident.getId();
    }

    static NotificationType notificationType(IncidentType type) {
        return switch (type) {
            case SENSOR_OFFLINE -> NotificationType.SENSOR_OFFLINE;
            case UNAUTHORIZED_ACCESS -> NotificationType.ACCESS_REFUSED;
            case INCONSISTENCY, SENSOR_ANOMALY, OTHER -> NotificationType.INCONSISTENCY;
        };
    }

    static AlertSeverity severity(IncidentType type) {
        return switch (type) {
            case UNAUTHORIZED_ACCESS -> AlertSeverity.CRITICAL;
            case SENSOR_OFFLINE, INCONSISTENCY, SENSOR_ANOMALY -> AlertSeverity.WARNING;
            case OTHER -> AlertSeverity.INFO;
        };
    }

    static String title(IncidentType type) {
        return switch (type) {
            case SENSOR_OFFLINE -> "Capteur hors ligne";
            case INCONSISTENCY -> "Incohérence d'état d'une place";
            case UNAUTHORIZED_ACCESS -> "Accès refusé";
            case SENSOR_ANOMALY -> "Anomalie de capteur";
            case OTHER -> "Incident signalé";
        };
    }
}
