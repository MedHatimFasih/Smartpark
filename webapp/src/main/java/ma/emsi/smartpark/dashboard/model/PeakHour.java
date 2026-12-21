package ma.emsi.smartpark.dashboard.model;

/** Entrées pendant une heure de la journée (0 à 23, heure du Maroc), sur 30 jours. */
public record PeakHour(int hour, long entries) {
}
