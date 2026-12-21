package ma.emsi.smartpark.notification.manager.api;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import ma.emsi.smartpark.notification.manager.service.AlertsCreated;

/** Prévient les pages ouvertes après le commit, quand les alertes sont lisibles en base. */
@ApplicationScoped
public class ManagerAlertBroadcaster {

    public void onAlertsCreated(@Observes(during = TransactionPhase.AFTER_SUCCESS) AlertsCreated event) {
        ManagerAlertSocket.signal();
    }
}
