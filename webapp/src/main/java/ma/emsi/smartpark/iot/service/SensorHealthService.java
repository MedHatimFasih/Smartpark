package ma.emsi.smartpark.iot.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;

/**
 * Santé des capteurs : passage OFFLINE après 90 s sans message (incident SENSOR_OFFLINE + alerte gestionnaire,
 * état de la place inchangé), purge des mesures après 90 jours.
 */
@ApplicationScoped
@Transactional
public class SensorHealthService {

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
    private IotSettings settings;

    @Inject
    private Event<SensorStateChanged> sensorEvents;

    public int markSilentSensorsOffline() {
        List<Sensor> silent = sensors.findSilentSince(EntityManagers.nowUtc().minusSeconds(settings.offlineSeconds()));
        for (Sensor sensor : silent) {
            sensor.markOffline();
            Optional<SpotSummary> spot = sensor.getSpotId() == null ? Optional.empty() : spotQuery.findById(sensor.getSpotId());
            spot.ifPresent(s -> {
                incidents.reportForSensor(s.parkingId(), s.id(), sensor.getId(), IncidentType.SENSOR_OFFLINE,
                        "Capteur " + sensor.getCode() + " (place " + s.number() + ") sans message depuis plus de "
                                + settings.offlineSeconds() + " s");
                sensorEvents.fire(new SensorStateChanged(sensor.getId(), sensor.getCode(), s.parkingId(), s.id(),
                        sensor.getOccupied(), false, Instant.now()));
            });
        }
        sensors.flush();
        return silent.size();
    }

    public int purgeOldMeasurements() {
        var limit = EntityManagers.nowUtc().minusDays(settings.retentionDays());
        return measurements.deleteBefore(limit) + rejected.deleteBefore(limit);
    }
}
