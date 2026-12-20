package ma.emsi.smartpark.payment.service;

import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;

/** Qui peut voir ou payer une réservation : son conducteur, le personnel du parking, l'administrateur. */
final class AccessRules {

    private AccessRules() {
    }

    static void requireReservationAccess(AccessGuard guard, ReservationInfo reservation) {
        if (guard.currentUserIdOrNull() == null) {
            return; // appel système (tâche planifiée d'un autre module)
        }
        RoleName role = guard.currentRole();
        if (role == RoleName.DRIVER) {
            if (reservation.userId() != guard.currentUserId()) {
                throw AccessGuard.forbidden();
            }
            return;
        }
        guard.requireParkingAccess(reservation.parkingId());
    }
}
