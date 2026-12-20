package ma.emsi.smartpark.iot.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorStatus;

/** Capteur renvoyé par l'API. */
public record SensorResponse(long id, String code, Long spotId, SensorStatus status, Integer battery,
                             LocalDateTime lastSeenAt, LocalDateTime createdAt) {

    public static SensorResponse of(Sensor s) {
        return new SensorResponse(s.getId(), s.getCode(), s.getSpotId(), s.getStatus(), s.getBattery(), s.getLastSeenAt(),
                s.getCreatedAt());
    }
}
