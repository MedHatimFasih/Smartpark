package ma.emsi.smartpark.reservation.service;

import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Expiration automatique, chaque minute. Singleton : deux passages ne se chevauchent jamais. */
@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class ReservationJobs {

    private static final Logger LOG = Logger.getLogger(ReservationJobs.class.getName());

    @Inject
    private ReservationService reservations;

    @Schedule(minute = "*", hour = "*", persistent = false)
    public void everyMinute() {
        try {
            int expired = reservations.expireOverdue();
            if (expired > 0) {
                LOG.info(() -> expired + " réservation(s) expirée(s)");
            }
        } catch (RuntimeException e) {
            LOG.log(Level.SEVERE, "Expiration des réservations en échec", e);
        }
    }
}
