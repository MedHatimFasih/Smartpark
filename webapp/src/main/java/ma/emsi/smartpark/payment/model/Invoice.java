package ma.emsi.smartpark.payment.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Facture d'un débit réussi (table invoice), numérotée SP-AAAA-NNNNNN.
 * total = parkingAmount - discount + penalty (contrainte ck_invoice_total).
 */
@Entity
@Table(name = "invoice")
public class Invoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id", nullable = false, unique = true, updatable = false)
    private Payment payment;

    @NotNull
    @Pattern(regexp = "SP-\\d{4}-\\d{6}")
    @Column(nullable = false, unique = true, length = 20, updatable = false)
    private String number;

    @NotNull
    @DecimalMin("0.00")
    @Column(name = "parking_amount", nullable = false, precision = 10, scale = 2)
    private BigDecimal parkingAmount;

    @NotNull
    @DecimalMin("0.00")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal discount;

    @NotNull
    @DecimalMin("0.00")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal penalty;

    @NotNull
    @DecimalMin("0.00")
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    protected Invoice() {
    }

    public Invoice(Payment payment, String number, BigDecimal parkingAmount, BigDecimal discount, BigDecimal penalty,
                   LocalDateTime issuedAt) {
        this.payment = payment;
        this.number = number;
        this.parkingAmount = parkingAmount;
        this.discount = discount;
        this.penalty = penalty;
        this.total = parkingAmount.subtract(discount).add(penalty);
        this.issuedAt = issuedAt;
    }

    public Long getId() {
        return id;
    }

    public Payment getPayment() {
        return payment;
    }

    public String getNumber() {
        return number;
    }

    public BigDecimal getParkingAmount() {
        return parkingAmount;
    }

    public BigDecimal getDiscount() {
        return discount;
    }

    public BigDecimal getPenalty() {
        return penalty;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public LocalDateTime getIssuedAt() {
        return issuedAt;
    }
}
