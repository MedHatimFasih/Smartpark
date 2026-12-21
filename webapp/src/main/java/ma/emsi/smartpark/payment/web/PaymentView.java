package ma.emsi.smartpark.payment.web;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.PaymentType;

/** Ligne de paiement pour les pages (conducteur et administration), détachée de l'EntityManager. */
public class PaymentView implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long id;
    private final Long reservationId;
    private final PaymentType type;
    private final PaymentPurpose purpose;
    private final PaymentStatus status;
    private final BigDecimal amount;
    private final int attempt;
    private final String transactionRef;
    private final String cardLast4;
    private final String failureReason;
    private final String reason;
    private final LocalDateTime createdAt;
    private final LocalDateTime processedAt;
    private final UserRef driver;
    private final String parkingName;

    public PaymentView(Payment p, UserRef driver, String parkingName) {
        this.id = p.getId();
        this.reservationId = p.getReservationId();
        this.type = p.getType();
        this.purpose = p.getPurpose();
        this.status = p.getStatus();
        this.amount = p.getAmount();
        this.attempt = p.getAttempt();
        this.transactionRef = p.getTransactionRef();
        this.cardLast4 = p.getCardLast4();
        this.failureReason = p.getFailureReason();
        this.reason = p.getReason();
        this.createdAt = p.getCreatedAt();
        this.processedAt = p.getProcessedAt();
        this.driver = driver;
        this.parkingName = parkingName;
    }

    /** Texte cherché par le filtre de l'administration. */
    boolean matches(String text) {
        if (text == null || text.isBlank()) {
            return true;
        }
        String q = text.trim().toLowerCase();
        return contains(transactionRef, q) || contains(parkingName, q) || String.valueOf(id).equals(q)
                || (reservationId != null && String.valueOf(reservationId).equals(q))
                || (driver != null && (contains(driver.getFullName(), q) || contains(driver.getEmail(), q)));
    }

    private static boolean contains(String value, String q) {
        return value != null && value.toLowerCase().contains(q);
    }

    public long getId() {
        return id;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public PaymentType getType() {
        return type;
    }

    public PaymentPurpose getPurpose() {
        return purpose;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public int getAttempt() {
        return attempt;
    }

    public String getTransactionRef() {
        return transactionRef;
    }

    public String getCardLast4() {
        return cardLast4;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public String getReason() {
        return reason;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getProcessedAt() {
        return processedAt;
    }

    public UserRef getDriver() {
        return driver;
    }

    public String getParkingName() {
        return parkingName;
    }
}
