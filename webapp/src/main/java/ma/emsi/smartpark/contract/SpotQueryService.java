package ma.emsi.smartpark.contract;

import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.contract.dto.SpotSummary;

/**
 * Lecture des places.
 * Fourni par M3 (Idriss), utilisé par M2, M4, M5, M7, M8.
 */
public interface SpotQueryService {

    /** Place par identifiant (même désactivée). */
    Optional<SpotSummary> findById(long spotId);

    /** Places actives d'un parking. category peut être null (toutes). */
    List<SpotSummary> findByParking(long parkingId, SpotCategory category);

    /** Places actives d'une zone, par numéro. */
    List<SpotSummary> findByZone(long zoneId);

    /** Nombre de places actives LIBRE d'une catégorie (null = toutes). */
    int countFree(long parkingId, SpotCategory category);
}
