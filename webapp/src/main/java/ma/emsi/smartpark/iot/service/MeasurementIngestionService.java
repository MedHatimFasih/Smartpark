package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.transaction.Transactional;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.iot.model.RejectReason;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorMeasurement;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;

/**
 * Réception d'un message MQTT {sensorId, occupied, battery, ts} sur smartpark/{parkingId}/spots/{spotId}/status :
 * validation, contrôle de l'association capteur ↔ place, doublons, historisation, capteur en ligne,
 * occupation vue par le capteur, détection des rebonds et des incohérences avec l'état de la place.
 * Une mesure ne change jamais l'état officiel d'une place (cahier des charges, section 5) :
 * une contradiction crée un incident (M3, contrat IncidentService), qui alerte le gestionnaire (M9).
 * Chaque changement de ce que voit le capteur est publié (événement SensorStateChanged du contrat).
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

    @Inject
    private Event<SensorStateChanged> sensorEvents;

    /** Résultat, utile aux tests et aux journaux. */
    public enum Outcome {
        /** Mesure enregistrée et appliquée. */
        ACCEPTED,
        /** Mesure valide mais plus ancienne que la dernière appliquée : historisée, sans effet sur l'occupation. */
        OUT_OF_ORDER,
        /** Message déjà reçu : ignoré (journalisé comme DUPLICATE). */
        DUPLICATE,
        /** Message invalide : journalisé dans sensor_rejected_message avec sa raison. */
        REJECTED
    }

    /** Message MQTT : pas de requête HTTP, on ouvre donc un contexte de requête (UserContext, lu à la création d'un incident). */
    @ActivateRequestContext
    public Outcome ingest(String topic, String payload) {
        if (payload != null && payload.getBytes(StandardCharsets.UTF_8).length > IotSettings.MAX_PAYLOAD_BYTES) {
            return reject(null, null, topic, payload, RejectReason.OTHER);
        }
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
        // Verrou sur le capteur : deux messages du même capteur sont traités l'un après l'autre (doublons, ordre)
        Sensor sensor = sensors.findByIdForUpdate(found.get().getId()).orElse(found.get());
        JsonValue v = json.get("occupied");
        if (v != JsonValue.TRUE && v != JsonValue.FALSE) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_JSON);
        }
        boolean occupied = v == JsonValue.TRUE;
        Integer battery = null;
        JsonValue b = json.get("battery");
        if (b instanceof JsonNumber number) {
            if (!number.isIntegral() || number.intValue() < 0 || number.intValue() > 100) {
                return reject(sensor, code, topic, payload, RejectReason.OTHER);
            }
            battery = number.intValue();
        } else if (b != null && b != JsonValue.NULL) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_JSON);
        }
        Optional<Instant> ts = MqttMessageParser.parseTimestamp(text(json.get("ts")));
        Instant now = Instant.now();
        if (ts.isEmpty() || !MqttMessageParser.isTimestampAcceptable(ts.get(), now, IotSettings.MAX_CLOCK_SKEW,
                IotSettings.MAX_AGE)) {
            return reject(sensor, code, topic, payload, RejectReason.INVALID_TIMESTAMP);
        }
        // Association capteur ↔ place : le topic doit désigner la place (et son parking) du capteur
        Optional<SpotSummary> spot = sensor.getSpotId() == null ? Optional.empty() : spotQuery.findById(sensor.getSpotId());
        if (spot.isEmpty() || spot.get().id() != ref.get().spotId() || spot.get().parkingId() != ref.get().parkingId()) {
            return reject(sensor, code, topic, payload, RejectReason.TOPIC_MISMATCH);
        }
        if (!spot.get().active()) {
            return reject(sensor, code, topic, payload, RejectReason.OTHER);
        }

        // MySQL garde les DATETIME à la seconde : même précision ici pour reconnaître un doublon
        LocalDateTime measuredAt = LocalDateTime.ofInstant(ts.get(), ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
        if (measurements.exists(sensor.getId(), measuredAt, occupied)) {
            reject(sensor, code, topic, payload, RejectReason.DUPLICATE);
            return Outcome.DUPLICATE;
        }
        measurements.add(new SensorMeasurement(sensor, occupied, battery, measuredAt));
        boolean backOnline = sensor.heartbeat(battery, EntityManagers.nowUtc());
        if (backOnline) {
            LOG.info(() -> "Capteur " + sensor.getCode() + " de nouveau en ligne");
        }
        if (sensor.isOlderThanLastMeasure(measuredAt)) {
            sensors.flush();
            if (backOnline) {
                publish(sensor, spot.get());
            }
            return Outcome.OUT_OF_ORDER;
        }
        boolean changed = sensor.observe(occupied, measuredAt);
        sensors.flush();
        detectAnomalies(sensor, spot.get(), occupied, measuredAt);
        if (changed || backOnline) {
            publish(sensor, spot.get());
        }
        return Outcome.ACCEPTED;
    }

    private void detectAnomalies(Sensor sensor, SpotSummary spot, boolean occupied, LocalDateTime measuredAt) {
        int flips = MqttMessageParser.countFlips(measurements.occupiedSince(sensor.getId(), measuredAt.minusMinutes(1)));
        if (flips > IotSettings.MAX_FLIPS_PER_MINUTE) {
            incidents.reportForSensor(spot.parkingId(), spot.id(), sensor.getId(), IncidentType.SENSOR_ANOMALY,
                    "Capteur " + sensor.getCode() + " : " + flips + " changements d'état en 1 minute (rebond)");
        }
        // À chaque mesure : l'état de la place peut changer sous un véhicule immobile (réservation expirée).
        // M3 ne recrée pas un incident encore ouvert de même type sur la même place.
        OccupancyPolicy.Verdict verdict = OccupancyPolicy.evaluate(spot.status(), occupied);
        if (verdict != OccupancyPolicy.Verdict.CONSISTENT) {
            incidents.reportForSensor(spot.parkingId(), spot.id(), sensor.getId(), IncidentType.INCONSISTENCY,
                    OccupancyPolicy.describe(verdict, spot.number(), sensor.getCode()));
        }
    }

    private void publish(Sensor sensor, SpotSummary spot) {
        sensorEvents.fire(new SensorStateChanged(sensor.getId(), sensor.getCode(), spot.parkingId(), spot.id(),
                sensor.getOccupied(), sensor.isOnline(), Instant.now()));
    }

    private Optional<Sensor> findSensor(JsonValue id, String code) {
        if (id instanceof JsonNumber number) {
            return sensors.findById(number.longValue());
        }
        return sensors.findByCode(code.toUpperCase());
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
