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

/** Mesure validée d'un capteur, conservée 90 jours (purge planifiée). Table sensor_measurement. */
@Entity
@Table(name = "sensor_measurement")
public class SensorMeasurement extends BaseEntity {

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "sensor_id", nullable = false, updatable = false)
    private Sensor sensor;

    @Column(name = "occupied", nullable = false, updatable = false)
    private boolean occupied;

    @Column(name = "battery", updatable = false)
    private Integer battery;

    /** Horodatage envoyé par le capteur (UTC). */
    @Column(name = "measured_at", nullable = false, updatable = false)
    private LocalDateTime measuredAt;

    @Column(name = "received_at", nullable = false, updatable = false)
    private LocalDateTime receivedAt;

    protected SensorMeasurement() {
    }

    public SensorMeasurement(Sensor sensor, boolean occupied, Integer battery, LocalDateTime measuredAt) {
        this.sensor = sensor;
        this.occupied = occupied;
        this.battery = battery;
        this.measuredAt = measuredAt;
    }

    @PrePersist
    void onCreate() {
        receivedAt = EntityManagers.nowUtc();
    }

    public Sensor getSensor() {
        return sensor;
    }

    public boolean isOccupied() {
        return occupied;
    }

    public Integer getBattery() {
        return battery;
    }

    public LocalDateTime getMeasuredAt() {
        return measuredAt;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }
}
