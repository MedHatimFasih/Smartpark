package ma.emsi.smartpark.iot.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.iot.model.SensorMeasurement;

/** Mesure renvoyée par l'API. */
public record MeasurementResponse(boolean occupied, Integer battery, LocalDateTime measuredAt, LocalDateTime receivedAt) {

    public static MeasurementResponse of(SensorMeasurement m) {
        return new MeasurementResponse(m.isOccupied(), m.getBattery(), m.getMeasuredAt(), m.getReceivedAt());
    }
}
