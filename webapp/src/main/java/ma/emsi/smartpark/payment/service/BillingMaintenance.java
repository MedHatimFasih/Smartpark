package ma.emsi.smartpark.payment.service;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Tâche quotidienne de M8 (00:10) : abonnements terminés passés en EXPIRED. */
@Singleton
public class BillingMaintenance {

    private static final Logger LOG = Logger.getLogger(BillingMaintenance.class.getName());

    @Inject
    private SubscriptionService subscriptions;

    @Schedule(second = "0", minute = "10", hour = "0", persistent = false, info = "smartpark-subscriptions-expire")
    public void expireSubscriptions() {
        try {
            int count = subscriptions.expireEnded();
            if (count > 0) {
                LOG.info(() -> count + " abonnement(s) expiré(s)");
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Expiration des abonnements impossible", e);
        }
    }
}
