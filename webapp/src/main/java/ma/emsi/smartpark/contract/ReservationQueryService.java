package ma.emsi.smartpark.contract;

import java.util.Optional;
import ma.emsi.smartpark.contract.dto.ReservationSummary;

/**
 * Lecture des réservations.
 * Fourni par M5 (Ahmed), utilisé par M3, M7, M8.
 */
public interface ReservationQueryService {

    /** Réservation par identifiant. */
    Optional<ReservationSummary> findById(long reservationId);

    /** Réservation active (confirmée ou en cours) d'une place. */
    Optional<ReservationSummary> findActiveBySpot(long spotId);
}
