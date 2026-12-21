package ma.emsi.smartpark.notification.manager.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.NotificationType;

/**
 * Seuils et activation des alertes (table alert_setting). parkingId null = réglage global, utilisé par les
 * parkings sans réglage propre. La colonne générée scope_id (unicité) n'est pas mappée.
 */
@Entity
@Table(name = "alert_setting")
public class AlertSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parking_id", updatable = false)
    private Long parkingId;

    @Min(1)
    @Max(100)
    @Column(name = "occupancy_threshold", nullable = false)
    private int occupancyThreshold = 90;

    @Min(30)
    @Column(name = "sensor_offline_seconds", nullable = false)
    private int sensorOfflineSeconds = 90;

    @Min(0)
    @Column(name = "cooldown_minutes", nullable = false)
    private int cooldownMinutes = 15;

    @Column(name = "notify_sensor_offline", nullable = false)
    private boolean notifySensorOffline = true;

    @Column(name = "notify_inconsistency", nullable = false)
    private boolean notifyInconsistency = true;

    @Column(name = "notify_access_refused", nullable = false)
    private boolean notifyAccessRefused = true;

    @Column(name = "notify_high_occupancy", nullable = false)
    private boolean notifyHighOccupancy = true;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "updated_by")
    private Long updatedBy;

    /** Réglage avec les valeurs du cahier des charges (90 %, 90 s, 15 min, tout activé). */
    public AlertSetting() {
    }

    public static AlertSetting forParking(Long parkingId, LocalDateTime now) {
        AlertSetting s = new AlertSetting();
        s.parkingId = parkingId;
        s.updatedAt = now;
        return s;
    }

    /** Ce type d'alerte est-il activé ? Les types sans interrupteur (paiement…) le sont toujours. */
    public boolean isEnabled(NotificationType type) {
        return switch (type) {
            case SENSOR_OFFLINE -> notifySensorOffline;
            case INCONSISTENCY -> notifyInconsistency;
            case ACCESS_REFUSED -> notifyAccessRefused;
            case HIGH_OCCUPANCY -> notifyHighOccupancy;
            default -> true;
        };
    }

    public void update(int occupancyThreshold, int sensorOfflineSeconds, int cooldownMinutes, boolean notifySensorOffline,
                       boolean notifyInconsistency, boolean notifyAccessRefused, boolean notifyHighOccupancy,
                       Long updatedBy, LocalDateTime now) {
        this.occupancyThreshold = occupancyThreshold;
        this.sensorOfflineSeconds = sensorOfflineSeconds;
        this.cooldownMinutes = cooldownMinutes;
        this.notifySensorOffline = notifySensorOffline;
        this.notifyInconsistency = notifyInconsistency;
        this.notifyAccessRefused = notifyAccessRefused;
        this.notifyHighOccupancy = notifyHighOccupancy;
        this.updatedBy = updatedBy;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public int getOccupancyThreshold() {
        return occupancyThreshold;
    }

    public int getSensorOfflineSeconds() {
        return sensorOfflineSeconds;
    }

    public int getCooldownMinutes() {
        return cooldownMinutes;
    }

    public boolean isNotifySensorOffline() {
        return notifySensorOffline;
    }

    public boolean isNotifyInconsistency() {
        return notifyInconsistency;
    }

    public boolean isNotifyAccessRefused() {
        return notifyAccessRefused;
    }

    public boolean isNotifyHighOccupancy() {
        return notifyHighOccupancy;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getUpdatedBy() {
        return updatedBy;
    }
}
