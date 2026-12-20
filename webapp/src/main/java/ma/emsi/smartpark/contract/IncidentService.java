package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.IncidentType;

/**
 * Création d'incidents.
 * Fourni par M3 (Idriss), utilisé par M4, M7.
 */
public interface IncidentService {

    /** Crée un incident et alerte le gestionnaire. spotId peut être null. */
    long report(long parkingId, Long spotId, IncidentType type, String description);
}
