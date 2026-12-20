package ma.emsi.smartpark.spot.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;

/** Incident renvoyé par l'API. */
public record IncidentResponse(long id, long parkingId, Long spotId, Long sensorId, Long reservationId, IncidentType type,
                               IncidentStatus status, String description, String resolution, Long reportedBy,
                               Long assignedTo, Long closedBy, LocalDateTime createdAt, LocalDateTime closedAt) {

    public static IncidentResponse of(Incident i) {
        return new IncidentResponse(i.getId(), i.getParkingId(), i.getSpotId(), i.getSensorId(), i.getReservationId(),
                i.getType(), i.getStatus(), i.getDescription(), i.getResolution(), i.getReportedBy(), i.getAssignedTo(),
                i.getClosedBy(), i.getCreatedAt(), i.getClosedAt());
    }
}
