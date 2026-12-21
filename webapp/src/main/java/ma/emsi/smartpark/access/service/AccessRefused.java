package ma.emsi.smartpark.access.service;

import ma.emsi.smartpark.common.error.BusinessException;

/** Passage refusé par un contrôle du QR. */
public class AccessRefused extends BusinessException {

    private static final long serialVersionUID = 1L;

    /** Raisons d'un refus. incident : crée un incident UNAUTHORIZED_ACCESS et alerte le gestionnaire. */
    public enum Reason {
        INVALID_QR(400, true, "QR Code invalide ou modifié"),
        WRONG_PARKING(409, true, "Ce QR Code est pour un autre parking"),
        ALREADY_USED(409, true, "QR Code déjà utilisé"),
        EXPIRED(409, true, "QR Code expiré"),
        NOT_ACTIVE(409, true, "La réservation n'est plus valable (annulée, expirée ou terminée)"),
        WRONG_DIRECTION(409, false, "Ce QR Code n'est pas pour ce passage"),
        TOO_EARLY(409, false, "Trop tôt : entrée possible 15 min avant le début du créneau");

        private final int status;
        private final boolean incident;
        private final String message;

        Reason(int status, boolean incident, String message) {
            this.status = status;
            this.incident = incident;
            this.message = message;
        }

        boolean createsIncident() {
            return incident;
        }
    }

    private final Reason reason;
    private final Long reservationId;
    private final Long spotId;

    AccessRefused(Reason reason, Long reservationId, Long spotId) {
        super(reason.status, reason.name(), reason.message);
        this.reason = reason;
        this.reservationId = reservationId;
        this.spotId = spotId;
    }

    public Reason getReason() {
        return reason;
    }

    Long getReservationId() {
        return reservationId;
    }

    Long getSpotId() {
        return spotId;
    }
}
