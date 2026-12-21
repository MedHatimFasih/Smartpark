package ma.emsi.smartpark.notification.manager.service;

import jakarta.annotation.Resource;
import jakarta.ejb.ConcurrencyManagement;
import jakarta.ejb.ConcurrencyManagementType;
import jakarta.ejb.Singleton;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.contract.ManagerAlertService;
import ma.emsi.smartpark.contract.event.IncidentReported;

/**
 * Transforme un incident enregistré en alerte pour les gestionnaires : après le commit, sans bloquer l'appelant
 * (Jakarta Concurrency), avec reprise en cas d'échec : 3 essais au plus, le 2e après 10 s, le 3e après 60 s.
 *
 * EJB et non bean CDI : un incident peut venir d'une tâche planifiée (capteur silencieux) ou d'un message MQTT. Une fois
 * leur transaction terminée il n'y a plus de contexte Jakarta EE, et Payara crée alors un bean CDI sans injecter ses
 * dépendances (alertes perdues). Le conteneur EJB rétablit le contexte à chaque appel.
 */
@Singleton
@ConcurrencyManagement(ConcurrencyManagementType.BEAN)
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class IncidentAlertDispatcher {

    private static final Logger LOG = Logger.getLogger(IncidentAlertDispatcher.class.getName());

    static final int MAX_ATTEMPTS = 3;
    private static final long[] DELAY_SECONDS = {0, 10, 60};

    @Resource
    private ManagedScheduledExecutorService executor;

    @Inject
    private ManagerAlertService alerts;

    public void onIncident(@Observes(during = TransactionPhase.AFTER_SUCCESS) IncidentReported event) {
        schedule(event, 1);
    }

    private void schedule(IncidentReported event, int attempt) {
        executor.schedule(() -> send(event, attempt), DELAY_SECONDS[attempt - 1], TimeUnit.SECONDS);
    }

    private void send(IncidentReported event, int attempt) {
        try {
            alerts.alert(event.parkingId(), event.incidentId(), event.type(), event.severity(), event.title(),
                    event.message());
        } catch (RuntimeException e) {
            if (attempt < MAX_ATTEMPTS) {
                LOG.log(Level.WARNING, "Alerte de l'incident " + event.incidentId() + " : essai " + attempt + " échoué", e);
                schedule(event, attempt + 1);
            } else {
                LOG.log(Level.SEVERE, "Alerte de l'incident " + event.incidentId() + " abandonnée ; l'incident reste à traiter", e);
            }
        }
    }
}
