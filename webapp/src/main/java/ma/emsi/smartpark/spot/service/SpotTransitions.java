package ma.emsi.smartpark.spot.service;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;

/**
 * Machine d'états d'une place (diagramme de la section 5 du cahier des charges).
 * LIBRE → RESERVEE (réservation) ; RESERVEE → LIBRE (annulation, expiration) ; RESERVEE → OCCUPEE (entrée) ;
 * OCCUPEE → LIBRE (sortie) ; LIBRE ↔ INDISPONIBLE (maintenance, gestionnaire seulement).
 * Un capteur ne force jamais une transition : il crée un incident d'incohérence.
 */
public final class SpotTransitions {

    private static final Set<StatusSource> OPERATIONS =
            EnumSet.of(StatusSource.RESERVATION, StatusSource.AGENT, StatusSource.SYSTEM, StatusSource.MANAGER);
    private static final Set<StatusSource> MAINTENANCE = EnumSet.of(StatusSource.MANAGER);

    private static final Map<SpotStatus, Map<SpotStatus, Set<StatusSource>>> ALLOWED = Map.of(
            SpotStatus.LIBRE, Map.of(
                    SpotStatus.RESERVEE, OPERATIONS,
                    SpotStatus.INDISPONIBLE, MAINTENANCE),
            SpotStatus.RESERVEE, Map.of(
                    SpotStatus.LIBRE, OPERATIONS,
                    SpotStatus.OCCUPEE, OPERATIONS),
            SpotStatus.OCCUPEE, Map.of(
                    SpotStatus.LIBRE, OPERATIONS),
            SpotStatus.INDISPONIBLE, Map.of(
                    SpotStatus.LIBRE, MAINTENANCE));

    private SpotTransitions() {
    }

    /** Vrai si la transition from → to est permise pour cette source. */
    public static boolean isAllowed(SpotStatus from, SpotStatus to, StatusSource source) {
        if (from == null || to == null || source == null || from == to) {
            return false;
        }
        Set<StatusSource> sources = ALLOWED.getOrDefault(from, Map.of()).get(to);
        return sources != null && sources.contains(source);
    }
}
