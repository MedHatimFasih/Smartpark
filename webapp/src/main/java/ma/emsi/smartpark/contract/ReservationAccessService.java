package ma.emsi.smartpark.contract;

import java.util.Optional;
import ma.emsi.smartpark.contract.dto.ReservationAccess;

/**
 * Passage d'une réservation à l'entrée et à la sortie.
 * Fourni par M5 (Ahmed), utilisé par M7. Droits et contrôles du QR : à la charge de M7.
 */
public interface ReservationAccessService {

    /** Lecture simple. */
    Optional<ReservationAccess> find(long reservationId);

    /** Lecture verrouillée jusqu'à la fin de la transaction : deux scans passent l'un après l'autre. */
    Optional<ReservationAccess> lock(long reservationId);

    /** CONFIRMEE → EN_COURS, avec l'historique. Autre statut : 409. */
    void enter(long reservationId, long agentId);

    /** EN_COURS → TERMINEE, avec l'historique. Autre statut : 409. */
    void exit(long reservationId, long agentId, String reason);
}
