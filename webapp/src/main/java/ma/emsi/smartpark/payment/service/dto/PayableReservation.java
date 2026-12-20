package ma.emsi.smartpark.payment.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Réservation du conducteur qui reste à payer. Classe à getters : lue par l'EL et sérialisée en JSON. */
public final class PayableReservation implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long reservationId;
    private final String label;
    private final LocalDateTime start;
    private final LocalDateTime end;
    private final BigDecimal amount;
    private final int attempts;

    public PayableReservation(long reservationId, String label, LocalDateTime start, LocalDateTime end, BigDecimal amount,
                              int attempts) {
        this.reservationId = reservationId;
        this.label = label;
        this.start = start;
        this.end = end;
        this.amount = amount;
        this.attempts = attempts;
    }

    public long getReservationId() {
        return reservationId;
    }

    public String getLabel() {
        return label;
    }

    public LocalDateTime getStart() {
        return start;
    }

    public LocalDateTime getEnd() {
        return end;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    /** Tentatives refusées (3 = paiement bloqué). */
    public int getAttempts() {
        return attempts;
    }

    public boolean isBlocked() {
        return attempts >= 3;
    }
}
