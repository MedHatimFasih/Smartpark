package ma.emsi.smartpark.notification.manager.service;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Tâche planifiée de M9 gestionnaire : contrôle de l'occupation des parkings chaque minute. */
@Singleton
public class OccupancyMonitor {

    private static final Logger LOG = Logger.getLogger(OccupancyMonitor.class.getName());

    @Inject
    private OccupancyAlertService occupancy;

    @Schedule(second = "0", minute = "*", hour = "*", persistent = false, info = "smartpark-occupancy-alerts")
    public void check() {
        try {
            int sent = occupancy.checkAll();
            if (sent > 0) {
                LOG.info(() -> sent + " alerte(s) d'occupation envoyée(s)");
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Contrôle d'occupation impossible", e);
        }
    }
}
