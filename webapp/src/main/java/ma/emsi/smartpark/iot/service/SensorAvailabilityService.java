package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.control.ActivateRequestContext;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.Optional;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.iot.model.RejectReason;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;

/**
 * Disponibilité des capteurs, topic smartpark/sensors/{code}/availability ("online" ou "offline").
 * "offline" est le testament MQTT du capteur : Mosquitto le publie dès qu'il perd le capteur sans déconnexion propre,
 * sans attendre les 90 s de silence de SensorHealthService. Capteur OFFLINE, incident SENSOR_OFFLINE (M3) et alerte
 * gestionnaire (M9) ; l'état de la place ne change pas (scénario T6 du cahier des charges).
 * "online" remet seulement le capteur en ligne : sa prochaine mesure dira si la place est occupée.
 */
@ApplicationScoped
@Transactional
public class SensorAvailabilityService {

    private static final Logger LOG = Logger.getLogger(SensorAvailabilityService.class.getName());

    @Inject
    private SensorRepository sensors;

    @Inject
    private RejectedMessageRepository rejected;

    @Inject
    private SpotQueryService spotQuery;

    @Inject
    private IncidentService incidents;

    @Inject
    private Event<SensorStateChanged> sensorEvents;

    /** Résultat, utile aux tests. */
    public enum Outcome { WENT_OFFLINE, WENT_ONLINE, UNCHANGED, REJECTED }

    /** Message MQTT : pas de requête HTTP, on ouvre donc un contexte de requête (UserContext, lu à la création d'un incident). */
    @ActivateRequestContext
    public Outcome onAvailability(String topic, String payload) {
        Optional<String> code = MqttTopics.availabilitySensor(topic);
        if (code.isEmpty()) {
            return reject(null, null, topic, payload, RejectReason.TOPIC_MISMATCH);
        }
        Optional<Sensor> found = sensors.findByCode(code.get());
        if (found.isEmpty()) {
            return reject(null, code.get(), topic, payload, RejectReason.UNKNOWN_SENSOR);
        }
        String value = payload == null ? "" : payload.trim().toLowerCase();
        if (value.isEmpty()) {
            // Message retenu effacé (arrêt propre du simulateur) : rien à faire, le silence de 90 s jouera son rôle
            return Outcome.UNCHANGED;
        }
        Sensor sensor = sensors.findByIdForUpdate(found.get().getId()).orElse(found.get());
        Optional<SpotSummary> spot = sensor.getSpotId() == null ? Optional.empty() : spotQuery.findById(sensor.getSpotId());
        if (MqttTopics.OFFLINE.equals(value)) {
            if (!sensor.markOffline()) {
                return Outcome.UNCHANGED;
            }
            sensors.flush();
            LOG.info(() -> "Capteur " + sensor.getCode() + " déconnecté (testament MQTT)");
            spot.ifPresent(s -> {
                incidents.reportForSensor(s.parkingId(), s.id(), sensor.getId(), IncidentType.SENSOR_OFFLINE,
                        "Capteur " + sensor.getCode() + " (place " + s.number() + ") déconnecté du broker MQTT");
                publish(sensor, s);
            });
            return Outcome.WENT_OFFLINE;
        }
        if (MqttTopics.ONLINE.equals(value)) {
            if (!sensor.heartbeat(null, EntityManagers.nowUtc())) {
                sensors.flush();
                return Outcome.UNCHANGED;
            }
            sensors.flush();
            spot.ifPresent(s -> publish(sensor, s));
            return Outcome.WENT_ONLINE;
        }
        return reject(sensor, code.get(), topic, payload, RejectReason.INVALID_JSON);
    }

    private void publish(Sensor sensor, SpotSummary spot) {
        sensorEvents.fire(new SensorStateChanged(sensor.getId(), sensor.getCode(), spot.parkingId(), spot.id(),
                sensor.getOccupied(), sensor.isOnline(), Instant.now()));
    }

    private Outcome reject(Sensor sensor, String code, String topic, String payload, RejectReason reason) {
        rejected.add(new SensorRejectedMessage(sensor, code, topic, payload, reason));
        return Outcome.REJECTED;
    }
}
