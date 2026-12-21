package ma.emsi.smartpark.iot.service;

import ma.emsi.smartpark.common.enums.SpotStatus;

/**
 * Confronte la mesure d'un capteur à l'état officiel de la place (M3), sans dépendance au serveur (testée par JUnit).
 * Règle du cahier des charges (section 5) : une mesure ne force jamais une transition. Une contradiction crée
 * un incident d'incohérence. Les cas normaux du parcours ne sont pas des contradictions :
 * véhicule sur une place RESERVEE (il arrive, l'entrée par QR suit) et place OCCUPEE vide (il part, la sortie suit).
 */
public final class OccupancyPolicy {

    /** Résultat de la confrontation. */
    public enum Verdict {
        /** Mesure compatible avec l'état de la place. */
        CONSISTENT,
        /** Véhicule détecté sur une place LIBRE : ni réservation ni entrée validée. */
        VEHICLE_ON_FREE_SPOT,
        /** Véhicule détecté sur une place INDISPONIBLE (maintenance). */
        VEHICLE_ON_UNAVAILABLE_SPOT
    }

    private OccupancyPolicy() {
    }

    public static Verdict evaluate(SpotStatus status, boolean occupied) {
        if (!occupied || status == null) {
            return Verdict.CONSISTENT;
        }
        return switch (status) {
            case LIBRE -> Verdict.VEHICLE_ON_FREE_SPOT;
            case INDISPONIBLE -> Verdict.VEHICLE_ON_UNAVAILABLE_SPOT;
            case RESERVEE, OCCUPEE -> Verdict.CONSISTENT;
        };
    }

    /** Texte de l'incident pour un verdict incohérent. */
    public static String describe(Verdict verdict, String spotNumber, String sensorCode) {
        return switch (verdict) {
            case VEHICLE_ON_FREE_SPOT -> "Place " + spotNumber + " : le capteur " + sensorCode
                    + " signale un véhicule alors que la place est LIBRE (ni réservation ni entrée validée)";
            case VEHICLE_ON_UNAVAILABLE_SPOT -> "Place " + spotNumber + " : le capteur " + sensorCode
                    + " signale un véhicule alors que la place est INDISPONIBLE (maintenance)";
            case CONSISTENT -> "";
        };
    }
}
