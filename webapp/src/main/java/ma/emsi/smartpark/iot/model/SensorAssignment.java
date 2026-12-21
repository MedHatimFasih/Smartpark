package ma.emsi.smartpark.iot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/** Période pendant laquelle un capteur est associé à une place. Table sensor_assignment. */
@Entity
@Table(name = "sensor_assignment")
public class SensorAssignment extends BaseEntity {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "sensor_id", nullable = false, updatable = false)
    private Sensor sensor;

    /** Place de M3, gardée par identifiant. */
    @Column(name = "spot_id", nullable = false, updatable = false)
    private Long spotId;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private LocalDateTime assignedAt;

    /** null = association en cours. */
    @Column(name = "unassigned_at")
    private LocalDateTime unassignedAt;

    /** Utilisateur de M1, gardé par identifiant ; null = système. */
    @Column(name = "assigned_by", updatable = false)
    private Long assignedBy;

    protected SensorAssignment() {
    }

    public SensorAssignment(Sensor sensor, Long spotId, Long assignedBy) {
        this.sensor = sensor;
        this.spotId = spotId;
        this.assignedBy = assignedBy;
    }

    @PrePersist
    void onCreate() {
        assignedAt = EntityManagers.nowUtc();
    }

    public void end() {
        this.unassignedAt = EntityManagers.nowUtc();
    }

    public Sensor getSensor() {
        return sensor;
    }

    public Long getSpotId() {
        return spotId;
    }

    public LocalDateTime getAssignedAt() {
        return assignedAt;
    }

    public LocalDateTime getUnassignedAt() {
        return unassignedAt;
    }

    public Long getAssignedBy() {
        return assignedBy;
    }
}
