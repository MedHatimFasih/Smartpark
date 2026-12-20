package ma.emsi.smartpark.contract;

import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.contract.dto.ParkingSummary;

/**
 * Lecture des parkings.
 * Fourni par M2 (Idriss), utilisé par M5, M10.
 */
public interface ParkingQueryService {

    /** Parking par identifiant. */
    Optional<ParkingSummary> findById(long parkingId);

    /** Parkings actifs dans un rayon, du plus proche au plus loin. */
    List<ParkingSummary> findNearby(double latitude, double longitude, int radiusMeters, SpotCategory category);
}
