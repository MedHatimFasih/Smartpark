package ma.emsi.smartpark.contract.event;

import java.time.Instant;

/**
 * Événement CDI émis par M4 quand ce que voit le capteur d'une place change : véhicule détecté ou parti,
 * capteur passé hors ligne ou revenu en ligne. Il ne change pas l'état officiel de la place (SpotStateService, M3) :
 * il informe M3 (plan des places), M9 et le WebSocket, sans qu'ils dépendent de M4.
 * Ajouté pour M4 (Idriss). Observer avec {@code @Observes(during = TransactionPhase.AFTER_SUCCESS)}.
 *
 * @param occupied dernière occupation mesurée ; null si le capteur n'a encore rien mesuré
 * @param online   faux si le capteur est hors ligne (silence de plus de 90 s ou déconnexion signalée par le broker)
 */
public record SensorStateChanged(
        long sensorId,
        String sensorCode,
        long parkingId,
        long spotId,
        Boolean occupied,
        boolean online,
        Instant at) {
}
