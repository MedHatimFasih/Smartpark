package ma.emsi.smartpark.iot.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/**
 * Capteur virtuel ou physique. Une place a au plus un capteur (sensor.spot_id unique).
 * La place appartient à M3 : gardée par son identifiant. Table sensor.
 */
@Entity
@Table(name = "sensor")
public class Sensor extends BaseEntity {

    /** Association courante ; l'historique complet est dans SensorAssignment. */
    @Column(name = "spot_id", unique = true)
    private Long spotId;

    @NotBlank
    @Size(max = 40)
    @Column(name = "code", nullable = false, unique = true, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SensorStatus status = SensorStatus.OFFLINE;

    @Min(0)
    @Max(100)
    @Column(name = "battery")
    private Integer battery;

    @Column(name = "last_seen_at")
    private LocalDateTime lastSeenAt;

    /** Dernière occupation mesurée (null : aucune mesure). Ce n'est pas l'état officiel de la place (M3). */
    @Column(name = "occupied")
    private Boolean occupied;

    /** Horodatage (UTC, capteur) de la mesure qui a donné occupied : une mesure plus ancienne arrivée en retard ne l'écrase pas. */
    @Column(name = "last_measured_at")
    private LocalDateTime lastMeasuredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Sensor() {
    }

    public Sensor(String code) {
        this.code = code;
    }

    @PrePersist
    void onCreate() {
        createdAt = EntityManagers.nowUtc();
    }

    /** Message valide reçu : le capteur est en ligne. Renvoie vrai s'il était hors ligne. */
    public boolean heartbeat(Integer battery, LocalDateTime receivedAt) {
        boolean wasOffline = status == SensorStatus.OFFLINE;
        this.status = SensorStatus.ONLINE;
        this.lastSeenAt = receivedAt;
        if (battery != null) {
            this.battery = battery;
        }
        return wasOffline;
    }

    /** Renvoie vrai si le capteur était en ligne (il vient donc de passer hors ligne). */
    public boolean markOffline() {
        boolean wasOnline = status == SensorStatus.ONLINE;
        this.status = SensorStatus.OFFLINE;
        return wasOnline;
    }

    /** Vrai si cette mesure est plus ancienne que la dernière appliquée (arrivée en retard). */
    public boolean isOlderThanLastMeasure(LocalDateTime measuredAt) {
        return lastMeasuredAt != null && measuredAt.isBefore(lastMeasuredAt);
    }

    /** Applique une mesure. Renvoie vrai si l'occupation vue par le capteur a changé (ou si c'est la première). */
    public boolean observe(boolean occupied, LocalDateTime measuredAt) {
        boolean changed = this.occupied == null || this.occupied != occupied;
        this.occupied = occupied;
        this.lastMeasuredAt = measuredAt;
        return changed;
    }

    public void assignTo(Long spotId) {
        this.spotId = spotId;
    }

    public Long getSpotId() {
        return spotId;
    }

    public String getCode() {
        return code;
    }

    public SensorStatus getStatus() {
        return status;
    }

    public Integer getBattery() {
        return battery;
    }

    public LocalDateTime getLastSeenAt() {
        return lastSeenAt;
    }

    public Boolean getOccupied() {
        return occupied;
    }

    public LocalDateTime getLastMeasuredAt() {
        return lastMeasuredAt;
    }

    public boolean isOnline() {
        return status == SensorStatus.ONLINE;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
