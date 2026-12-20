package ma.emsi.smartpark.notification.manager.service.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Réglage d'alerte saisi (mêmes bornes que les contraintes CHECK de alert_setting). */
public record AlertSettingRequest(
        @Min(value = 1, message = "Seuil d'occupation entre 1 et 100 %") @Max(value = 100, message = "Seuil d'occupation entre 1 et 100 %") int occupancyThreshold,
        @Min(value = 30, message = "Délai hors ligne d'au moins 30 secondes") @Max(3600) int sensorOfflineSeconds,
        @Min(value = 0, message = "Délai anti-rafale positif") @Max(1440) int cooldownMinutes,
        boolean notifySensorOffline,
        boolean notifyInconsistency,
        boolean notifyAccessRefused,
        boolean notifyHighOccupancy) {
}
