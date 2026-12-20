package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorAssignment;
import ma.emsi.smartpark.iot.model.SensorMeasurement;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorAssignmentRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;

/**
 * Gestion des capteurs (M4) : enregistrement, association à une place, historiques.
 * Administrateur, ou gestionnaire pour les places de ses parkings. Les capteurs libres sont visibles par tous les deux.
 */
@ApplicationScoped
@Transactional
public class SensorService {

    @Inject
    private SensorRepository sensors;

    @Inject
    private SensorAssignmentRepository assignments;

    @Inject
    private SensorMeasurementRepository measurements;

    @Inject
    private RejectedMessageRepository rejected;

    @Inject
    private SpotQueryService spotQuery;

    @Inject
    private AccessGuard guard;

    /** Capteurs d'un parking ; withUnassigned ajoute les capteurs libres. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Sensor> list(long parkingId, boolean withUnassigned) {
        requireManager(parkingId);
        Set<Long> spotIds = spotQuery.findByParking(parkingId, null).stream().map(SpotSummary::id).collect(Collectors.toSet());
        List<Sensor> list = new ArrayList<>(sensors.findBySpots(spotIds));
        if (withUnassigned) {
            list.addAll(sensors.findUnassigned());
        }
        return list;
    }

    /** Places actives du parking, par identifiant (pour afficher le numéro de la place d'un capteur). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Map<Long, SpotSummary> spotsOf(long parkingId) {
        return spotQuery.findByParking(parkingId, null).stream()
                .collect(Collectors.toMap(SpotSummary::id, Function.identity()));
    }

    /** Places actives du parking qui n'ont pas encore de capteur. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<SpotSummary> spotsWithoutSensor(long parkingId) {
        requireManager(parkingId);
        List<SpotSummary> spots = spotQuery.findByParking(parkingId, null);
        Set<Long> equipped = sensors.findBySpots(spots.stream().map(SpotSummary::id).toList()).stream()
                .map(Sensor::getSpotId).collect(Collectors.toSet());
        return spots.stream().filter(s -> !equipped.contains(s.id())).toList();
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public Sensor get(long sensorId) {
        Sensor sensor = sensors.findById(sensorId).orElseThrow(() -> BusinessException.notFound("Capteur introuvable"));
        requireAccess(sensor);
        return sensor;
    }

    /** Nouveau capteur, hors ligne et sans place. Code unique (ex. CAP-000123). */
    public Sensor register(String code) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (code == null || !code.trim().matches("[A-Za-z0-9_-]{3,40}")) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Code : 3 à 40 lettres, chiffres, tirets ou soulignés");
        }
        String clean = code.trim().toUpperCase();
        if (sensors.findByCode(clean).isPresent()) {
            throw BusinessException.conflict("SENSOR_CODE_TAKEN", "Le code " + clean + " existe déjà");
        }
        return sensors.save(new Sensor(clean));
    }

    /** Associe le capteur à une place sans capteur (l'ancienne association est close). */
    public Sensor assign(long sensorId, long spotId) {
        Sensor sensor = sensors.findByIdForUpdate(sensorId).orElseThrow(() -> BusinessException.notFound("Capteur introuvable"));
        requireAccess(sensor);
        SpotSummary spot = spotQuery.findById(spotId).filter(SpotSummary::active)
                .orElseThrow(() -> BusinessException.notFound("Place introuvable"));
        requireManager(spot.parkingId());
        if (Long.valueOf(spotId).equals(sensor.getSpotId())) {
            return sensor;
        }
        sensors.findBySpot(spotId).ifPresent(other -> {
            throw BusinessException.conflict("SPOT_HAS_SENSOR", "La place " + spot.number() + " a déjà le capteur " + other.getCode());
        });
        closeCurrent(sensor);
        sensor.assignTo(spotId);
        sensors.flush();
        assignments.add(new SensorAssignment(sensor, spotId, guard.currentUserIdOrNull()));
        sensors.flush();
        return sensor;
    }

    /** Retire le capteur de sa place. */
    public Sensor unassign(long sensorId) {
        Sensor sensor = sensors.findByIdForUpdate(sensorId).orElseThrow(() -> BusinessException.notFound("Capteur introuvable"));
        requireAccess(sensor);
        if (sensor.getSpotId() == null) {
            return sensor;
        }
        closeCurrent(sensor);
        sensor.assignTo(null);
        sensors.flush();
        return sensor;
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<SensorMeasurement> measurements(long sensorId, int max) {
        get(sensorId);
        return measurements.findLatest(sensorId, clamp(max));
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<SensorAssignment> assignments(long sensorId) {
        get(sensorId);
        return assignments.findBySensor(sensorId);
    }

    /** Messages rejetés d'un capteur ; sensorId null = tous (administrateur seulement). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<SensorRejectedMessage> rejectedMessages(Long sensorId, int max) {
        if (sensorId == null) {
            guard.requireRole(RoleName.ADMIN);
        } else {
            get(sensorId);
        }
        return rejected.findLatest(sensorId, clamp(max));
    }

    private void closeCurrent(Sensor sensor) {
        assignments.findCurrent(sensor.getId()).ifPresent(SensorAssignment::end);
    }

    /** Capteur libre : administrateur ou gestionnaire. Capteur associé : périmètre du parking de sa place. */
    private void requireAccess(Sensor sensor) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (sensor.getSpotId() != null) {
            long parkingId = spotQuery.findById(sensor.getSpotId()).map(SpotSummary::parkingId).orElse(0L);
            guard.requireParkingAccess(parkingId);
        }
    }

    private void requireManager(long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        guard.requireParkingAccess(parkingId);
    }

    private static int clamp(int max) {
        return Math.min(Math.max(max, 1), 500);
    }
}
