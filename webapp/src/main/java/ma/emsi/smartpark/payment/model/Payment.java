package ma.emsi.smartpark.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.PaymentStatus;

/**
 * Ligne de paiement (table payment). Un débit vise une réservation ou un abonnement ;
 * un remboursement pointe vers le débit remboursé (parentPaymentId) et reprend sa cible.
 * La réservation appartient à M5 : on garde seulement son identifiant.
 */
@Entity
@Table(name = "payment")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "subscription_id")
    private Long subscriptionId;

    @Column(name = "parent_payment_id")
    private Long parentPaymentId;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PaymentType type;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentPurpose purpose;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PaymentStatus status = PaymentStatus.PENDING;

    @NotNull
    @DecimalMin("0.00")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Min(1)
    @Max(3)
    @Column(nullable = false)
    private int attempt = 1;

    @Size(max = 64)
    @Column(name = "transaction_ref", length = 64, unique = true)
    private String transactionRef;

    @Pattern(regexp = "\\d{4}")
    @Column(name = "card_last4", length = 4)
    private String cardLast4;

    @Size(max = 255)
    @Column(name = "failure_reason")
    private String failureReason;

    @Size(max = 255)
    @Column(name = "reason")
    private String reason;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "processed_at")
    private LocalDateTime processedAt;

    protected Payment() {
    }

    /** Débit en attente de la passerelle. Exactement une cible : réservation ou abonnement. */
    public static Payment charge(Long reservationId, Long subscriptionId, PaymentPurpose purpose, BigDecimal amount,
                                 int attempt, String cardLast4, LocalDateTime now) {
        Payment p = new Payment();
        p.type = PaymentType.CHARGE;
        p.reservationId = reservationId;
        p.subscriptionId = subscriptionId;
        p.purpose = purpose;
        p.amount = amount;
        p.attempt = attempt;
        p.cardLast4 = cardLast4;
        p.createdAt = now;
        return p;
    }

    /** Remboursement (toujours accepté par la passerelle simulée) d'un débit réussi. */
    public static Payment refundOf(Payment charge, BigDecimal amount, String reason, Long author, String transactionRef,
                                   LocalDateTime now) {
        Payment p = new Payment();
        p.type = PaymentType.REFUND;
        p.parentPaymentId = charge.id;
        p.reservationId = charge.reservationId;
        p.subscriptionId = charge.subscriptionId;
        p.purpose = charge.purpose;
        p.amount = amount;
        p.cardLast4 = charge.cardLast4;
        p.reason = reason;
        p.createdBy = author;
        p.transactionRef = transactionRef;
        p.status = PaymentStatus.SUCCEEDED;
        p.createdAt = now;
        p.processedAt = now;
        return p;
    }

    public void succeed(String transactionRef, LocalDateTime now) {
        this.status = PaymentStatus.SUCCEEDED;
        this.transactionRef = transactionRef;
        this.processedAt = now;
    }

    public void fail(String transactionRef, String failureReason, LocalDateTime now) {
        this.status = PaymentStatus.FAILED;
        this.transactionRef = transactionRef;
        this.failureReason = failureReason == null || failureReason.length() <= 255 ? failureReason : failureReason.substring(0, 255);
        this.processedAt = now;
    }

    /** Débit entièrement remboursé. */
    public void markRefunded() {
        this.status = PaymentStatus.REFUNDED;
    }

    public boolean isRefundableCharge() {
        return type == PaymentType.CHARGE && (status == PaymentStatus.SUCCEEDED || status == PaymentStatus.REFUNDED);
    }

    public Long getId() {
        return id;
    }

    public Long getReservationId() {
        return reservationId;
    }

    public Long getSubscriptionId() {
        return subscriptionId;
    }

    public Long getParentPaymentId() {
        return parentPaymentId;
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

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getProcessedAt() {
        return processedAt;
    }
}
