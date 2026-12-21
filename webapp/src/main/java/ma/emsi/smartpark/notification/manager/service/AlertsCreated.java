package ma.emsi.smartpark.notification.manager.service;

/** Événement interne à M9 gestionnaire : des alertes viennent d'être enregistrées pour ce parking. */
public record AlertsCreated(long parkingId) {
}
