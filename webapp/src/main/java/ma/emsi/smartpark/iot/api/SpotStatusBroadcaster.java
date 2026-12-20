package ma.emsi.smartpark.iot.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import ma.emsi.smartpark.contract.event.SpotStatusChanged;

/**
 * Relaie les changements d'état des places (événement de M3) vers le WebSocket, après le commit seulement :
 * un changement annulé n'est jamais affiché.
 */
@ApplicationScoped
public class SpotStatusBroadcaster {

    public void onSpotStatusChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) SpotStatusChanged event) {
        String json = "{\"spotId\":" + event.spotId() + ",\"status\":\"" + event.newStatus().name()
                + "\",\"ts\":\"" + event.at() + "\"}";
        SpotStatusSocket.broadcast(event.parkingId(), json);
    }
}
