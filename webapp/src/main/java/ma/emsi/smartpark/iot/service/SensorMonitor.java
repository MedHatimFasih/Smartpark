package ma.emsi.smartpark.iot.service;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Tâches planifiées de M4 (EJB Singleton, timers non persistants) :
 * capteurs hors ligne toutes les 30 s, purge des mesures chaque nuit à 03:15.
 * Le travail transactionnel est fait par SensorHealthService.
 */
@Singleton
public class SensorMonitor {

    private static final Logger LOG = Logger.getLogger(SensorMonitor.class.getName());

    @Inject
    private SensorHealthService health;

    @Schedule(second = "*/30", minute = "*", hour = "*", persistent = false, info = "smartpark-sensors-offline")
    public void detectOffline() {
        try {
            int count = health.markSilentSensorsOffline();
            if (count > 0) {
                LOG.info(() -> count + " capteur(s) passé(s) hors ligne");
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Détection des capteurs hors ligne impossible", e);
        }
    }

    @Schedule(second = "0", minute = "15", hour = "3", persistent = false, info = "smartpark-measures-purge")
    public void purge() {
        try {
            int count = health.purgeOldMeasurements();
            LOG.info(() -> count + " mesure(s) ou message(s) rejeté(s) purgé(s)");
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Purge des mesures impossible", e);
        }
    }
}
