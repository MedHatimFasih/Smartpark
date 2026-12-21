package ma.emsi.smartpark.notification.manager.api.dto;

import ma.emsi.smartpark.notification.manager.model.AlertSetting;

/** Réglage d'alerte renvoyé par l'API (parkingId null = global ; own = réglage propre au parking). */
public record AlertSettingResponse(Long parkingId, boolean own, int occupancyThreshold, int sensorOfflineSeconds,
                                   int cooldownMinutes, boolean notifySensorOffline, boolean notifyInconsistency,
                                   boolean notifyAccessRefused, boolean notifyHighOccupancy) {

    public static AlertSettingResponse of(Long requestedParkingId, AlertSetting s) {
        boolean own = requestedParkingId == null ? s.getParkingId() == null : requestedParkingId.equals(s.getParkingId());
        return new AlertSettingResponse(requestedParkingId, own, s.getOccupancyThreshold(), s.getSensorOfflineSeconds(),
                s.getCooldownMinutes(), s.isNotifySensorOffline(), s.isNotifyInconsistency(), s.isNotifyAccessRefused(),
                s.isNotifyHighOccupancy());
    }
}
