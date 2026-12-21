package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.IncidentType;

/**
 * Création d'incidents.
 * Fourni par M3 (Idriss), utilisé par M4, M7.
 */
public interface IncidentService {

    /** Crée un incident et alerte le gestionnaire. spotId peut être null. */
    long report(long parkingId, Long spotId, IncidentType type, String description);

    /**
     * Même chose pour un incident lié à un capteur (SENSOR_OFFLINE, SENSOR_ANOMALY, INCONSISTENCY).
     * Ajouté pour M4 (Idriss). Un incident encore ouvert de même type sur la même place n'est pas dupliqué.
     */
    long reportForSensor(long parkingId, Long spotId, long sensorId, IncidentType type, String description);
}
