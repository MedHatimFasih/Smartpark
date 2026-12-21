package ma.emsi.smartpark.iot.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.contract.event.SpotStatusChanged;

/**
 * Relaie vers le WebSocket, après le commit seulement (un changement annulé n'est jamais affiché) :
 * les changements d'état des places (événement de M3) : {"spotId":12,"status":"OCCUPEE","ts":"..."} ;
 * ce que voient les capteurs (événement de M4) : {"type":"sensor","spotId":12,"sensorId":3,"occupied":true,"online":true,"ts":"..."}.
 * Les pages qui n'attendent que des états de place ignorent le second message (pas de champ status).
 */
@ApplicationScoped
public class SpotStatusBroadcaster {

    public void onSpotStatusChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) SpotStatusChanged event) {
        String json = "{\"spotId\":" + event.spotId() + ",\"status\":\"" + event.newStatus().name()
                + "\",\"ts\":\"" + event.at() + "\"}";
        SpotStatusSocket.broadcast(event.parkingId(), json);
    }

    public void onSensorStateChanged(@Observes(during = TransactionPhase.AFTER_SUCCESS) SensorStateChanged event) {
        SpotStatusSocket.broadcast(event.parkingId(), sensorJson(event));
    }

    static String sensorJson(SensorStateChanged event) {
        return "{\"type\":\"sensor\",\"spotId\":" + event.spotId() + ",\"sensorId\":" + event.sensorId()
                + ",\"occupied\":" + event.occupied() + ",\"online\":" + event.online()
                + ",\"ts\":\"" + event.at() + "\"}";
    }
}
