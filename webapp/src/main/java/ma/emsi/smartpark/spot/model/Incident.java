package ma.emsi.smartpark.spot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/**
 * Incident d'un parking : capteur hors ligne, incohérence, accès refusé...
 * Parking, capteur, réservation et utilisateurs appartiennent à d'autres modules : gardés par identifiant.
 * Table incident.
 */
@Entity
@Table(name = "incident")
public class Incident extends BaseEntity {

    @NotNull
    @Column(name = "parking_id", nullable = false, updatable = false)
    private Long parkingId;

    @Column(name = "spot_id", updatable = false)
    private Long spotId;

    @Column(name = "sensor_id", updatable = false)
    private Long sensorId;

    @Column(name = "reservation_id", updatable = false)
    private Long reservationId;

    @Column(name = "reported_by", updatable = false)
    private Long reportedBy;

    @Column(name = "assigned_to")
    private Long assignedTo;

    @Column(name = "closed_by")
    private Long closedBy;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, updatable = false)
    private IncidentType type;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private IncidentStatus status = IncidentStatus.OPEN;

    @NotBlank
    @Size(max = 500)
    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Size(max = 500)
    @Column(name = "resolution", length = 500)
    private String resolution;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    protected Incident() {
    }

    public Incident(Long parkingId, Long spotId, Long sensorId, Long reservationId, IncidentType type,
                    String description, Long reportedBy) {
        this.parkingId = parkingId;
        this.spotId = spotId;
        this.sensorId = sensorId;
        this.reservationId = reservationId;
        this.type = type;
        this.description = description;
        this.reportedBy = reportedBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = EntityManagers.nowUtc();
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = EntityManagers.nowUtc();
    }

    /** Prise en charge par un gestionnaire : OPEN ou IN_PROGRESS → IN_PROGRESS. */
    public void takeCharge(Long managerId) {
        this.status = IncidentStatus.IN_PROGRESS;
        this.assignedTo = managerId;
    }

    /** Clôture avec un commentaire (la contrainte SQL exige closed_at). */
    public void close(Long managerId, String resolution) {
        this.status = IncidentStatus.CLOSED;
        this.closedBy = managerId;
        this.resolution = resolution;
        this.closedAt = EntityManagers.nowUtc();
        if (assignedTo == null) {
            assignedTo = managerId;
        }
    }

    public boolean isClosed() {
        return status == IncidentStatus.CLOSED;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public Long getSpotId() {
        return spotId;
    }

    public Long getSensorId() {
        return sensorId;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public Long getReportedBy() {
        return reportedBy;
    }

    public Long getAssignedTo() {
        return assignedTo;
    }

    public Long getClosedBy() {
        return closedBy;
    }

    public IncidentType getType() {
        return type;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public String getDescription() {
        return description;
    }

    public String getResolution() {
        return resolution;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }
}
