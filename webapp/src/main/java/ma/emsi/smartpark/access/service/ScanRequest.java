package ma.emsi.smartpark.access.service;

import ma.emsi.smartpark.access.model.Direction;

/**
 * Un scan de l'agent. parkingId : où il se trouve. expected et reservationId : imposés par l'API, null depuis la page.
 * cardNumber : carte de test pour encaisser à la sortie, ou null. payLater : laisser sortir sans encaisser.
 */
public record ScanRequest(long parkingId, String token, Direction expected, Long reservationId, String cardNumber, boolean payLater) {

    /** Sans le jeton ni la carte : ce texte peut finir dans un journal. */
    @Override
    public String toString() {
        return "ScanRequest[parkingId=" + parkingId + ", reservationId=" + reservationId + ", payLater=" + payLater + "]";
    }
}
