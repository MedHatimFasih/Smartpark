package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.json.JsonException;
import jakarta.transaction.Transactional;
import java.io.StringReader;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.iot.model.RejectReason;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorMeasurement;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;

/**
 * Réception d'un message MQTT {sensorId, occupied, battery, ts} : validation, historisation,
 * capteur en ligne, détection des rebonds et des incohérences avec l'état de la place.
 * Une mesure ne change jamais l'état d'une place : une contradiction crée un incident (M3), qui alerte (M9).
 */
@ApplicationScoped
@Transactional
public class MeasurementIngestionService {

    private static final Logger LOG = Logger.getLogger(MeasurementIngestionService.class.getName());

    @Inject
    private SensorRepository sensors;

    @Inject
    private SensorMeasurementRepository measurements;

    @Inject
    private RejectedMessageRepository rejected;

    @Inject
    private SpotQueryService spotQuery;

    @Inject
    private IncidentService incidents;

    /** Résultat, utile aux tests et aux journaux. */
    public enum Outcome { ACCEPTED, REJECTED }

    public Outcome ingest(String topic, String payload) {
        Optional<MqttMessageParser.TopicRef> ref = MqttMessageParser.parseTopic(topic);
        JsonObject json;
        try (JsonReader reader = Json.createReader(new StringReader(payload == null ? "" : payload))) {
            json = reader.readObject();
        } catch (JsonException | IllegalStateException e) {
            return reject(null, null, topic, payload, RejectReason.INVALID_JSON);
        }
        String code = sensorKey(json.get("sensorId"));
        if (ref.isEmpty()) {
            return reject(null, code, topic, payload, RejectReason.TOPIC_MISMATCH);
        }
        Optional<Sensor> found = code == null ? Optional.empty() : findSensor(json.get("sensorId"), code);
        if (found.isEmpty()) {
            return reject(null, code, topic, payload, RejectReason.UNKNOWN_SENSOR);
        }
        Sensor sensor = found.get();
        JsonValue v = json.get("occupied");
        if (v != JsonValue.TRUE && v != JsonValue.FALSE) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_JSON);
        }
        boolean occupied = v == JsonValue.TRUE;
        Integer battery = null;
        JsonValue b = json.get("battery");
        if (b instanceof JsonNumber number) {
            battery = number.intValue();
            if (battery < 0 || battery > 100) {
                return reject(sensor, code, topic, payload, RejectReason.OTHER);
            }
        } else if (b != null && b != JsonValue.NULL) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_JSON);
        }
        Optional<Instant> ts = MqttMessageParser.parseTimestamp(text(json.get("ts")));
        Instant now = Instant.now();
        if (ts.isEmpty() || !MqttMessageParser.isTimestampAcceptable(ts.get(), now, IotSettings.MAX_CLOCK_SKEW,
                IotSettings.MAX_AGE)) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_TIMESTAMP);
        }
        Optional<SpotSummary> spot = sensor.getSpotId() == null ? Optional.empty() : spotQuery.findById(sensor.getSpotId());
        if (spot.isEmpty() || spot.get().id() != ref.get().spotId() || spot.get().parkingId() != ref.get().parkingId()) {
            return reject(sensor, code, topic, payload, RejectReason.TOPIC_MISMATCH);
        }

        LocalDateTime measuredAt = LocalDateTime.ofInstant(ts.get(), ZoneOffset.UTC);
        measurements.add(new SensorMeasurement(sensor, occupied, battery, measuredAt));
        if (sensor.heartbeat(battery, EntityManagers.nowUtc())) {
            LOG.info(() -> "Capteur " + sensor.getCode() + " de nouveau en ligne");
        }
        sensors.flush();
        detectAnomalies(sensor, spot.get(), occupied, measuredAt);
        return Outcome.ACCEPTED;
    }

    private void detectAnomalies(Sensor sensor, SpotSummary spot, boolean occupied, LocalDateTime measuredAt) {
        int flips = MqttMessageParser.countFlips(measurements.occupiedSince(sensor.getId(), measuredAt.minusMinutes(1)));
        if (flips > IotSettings.MAX_FLIPS_PER_MINUTE) {
            incidents.reportForSensor(spot.parkingId(), spot.id(), sensor.getId(), IncidentType.SENSOR_ANOMALY,
                    "Capteur " + sensor.getCode() + " : " + flips + " changements d'état en 1 minute (rebond)");
        }
        if (occupied && (spot.status() == SpotStatus.LIBRE || spot.status() == SpotStatus.INDISPONIBLE)) {
            incidents.reportForSensor(spot.parkingId(), spot.id(), sensor.getId(), IncidentType.INCONSISTENCY,
                    "Place " + spot.number() + " : le capteur " + sensor.getCode() + " signale un véhicule alors que la place est "
                            + spot.status() + " (ni réservation ni entrée validée)");
        }
    }

    private Optional<Sensor> findSensor(JsonValue id, String code) {
        if (id instanceof JsonNumber number) {
            return sensors.findById(number.longValue());
        }
        return sensors.findByCode(code);
    }

    private Outcome reject(Sensor sensor, String code, String topic, String payload, RejectReason reason) {
        rejected.add(new SensorRejectedMessage(sensor, code, topic, payload, reason));
        LOG.log(Level.FINE, "Message MQTT rejeté ({0}) sur {1}", new Object[] {reason, topic});
        return Outcome.REJECTED;
    }

    private static String sensorKey(JsonValue value) {
        if (value instanceof JsonString s) {
            return s.getString().trim().isEmpty() ? null : s.getString().trim();
        }
        if (value instanceof JsonNumber n) {
            return n.toString();
        }
        return null;
    }

    private static String text(JsonValue value) {
        if (value instanceof JsonString s) {
            return s.getString();
        }
        if (value instanceof JsonNumber n) {
            return String.valueOf(n.longValue());
        }
        return null;
    }
}
