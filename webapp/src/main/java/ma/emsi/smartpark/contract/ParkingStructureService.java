package ma.emsi.smartpark.contract;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;

/**
 * Structure des parkings : zones, personnel, occupation.
 * Fourni par M2 (Idriss), utilisé par M3, M4, M6, M9 gestionnaire, M10.
 */
public interface ParkingStructureService {

    /** Parking qui contient la zone (zone active ou non). */
    Optional<Long> parkingIdOfZone(long zoneId);

    /** Zones actives d'un parking, par étage puis code. */
    List<ZoneSummary> activeZones(long parkingId);

    /** Parkings actifs et non supprimés. */
    List<Long> activeParkingIds();

    /** Tous les parkings non supprimés (actifs ou non), par nom. */
    List<ParkingSummary> allParkings();

    /** Gestionnaires affectés au parking. */
    Set<Long> managerIds(long parkingId);

    /** Compteurs de places actives du parking (vue v_parking_capacity). */
    Optional<OccupancySnapshot> occupancy(long parkingId);
}
