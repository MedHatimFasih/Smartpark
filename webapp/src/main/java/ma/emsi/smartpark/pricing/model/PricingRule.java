package ma.emsi.smartpark.pricing.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.model.BaseEntity;
import ma.emsi.smartpark.common.persistence.EntityManagers;

/**
 * Version d'une règle tarifaire, globale (parkingId null) ou propre à un parking. Table pricing_rule.
 * Une version n'est jamais modifiée après création (prix garanti des réservations) : seule validTo est fixée
 * quand une nouvelle version la remplace. Valeurs par défaut = cahier des charges.
 */
@Entity
@Table(name = "pricing_rule")
public class PricingRule extends BaseEntity {

    /** Parking de M2 gardé par identifiant ; null = règle globale. */
    @Column(name = "parking_id", updatable = false)
    private Long parkingId;

    @Column(name = "version", nullable = false, updatable = false)
    private int version;

    @Column(name = "label", length = 120, updatable = false)
    private String label;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDateTime validFrom;

    @Column(name = "valid_to")
    private LocalDateTime validTo;

    @Column(name = "rate_standard", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal rateStandard = new BigDecimal("8.00");

    @Column(name = "rate_pmr", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal ratePmr = new BigDecimal("8.00");

    @Column(name = "rate_electrique", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal rateElectrique = new BigDecimal("12.00");

    @Column(name = "rate_moto", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal rateMoto = new BigDecimal("4.00");

    @Column(name = "k_occupancy_low", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefOccupancyLow = new BigDecimal("0.90");

    @Column(name = "k_occupancy_normal", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefOccupancyNormal = new BigDecimal("1.00");

    @Column(name = "k_occupancy_high", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefOccupancyHigh = new BigDecimal("1.25");

    @Column(name = "k_occupancy_full", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefOccupancyFull = new BigDecimal("1.50");

    @Column(name = "k_hour_off_peak", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefOffPeak = new BigDecimal("0.80");

    @Column(name = "k_hour_peak", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefPeak = new BigDecimal("1.20");

    @Column(name = "k_sunday_holiday", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal coefSundayHoliday = new BigDecimal("0.90");

    @Column(name = "discount_subscriber", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal discountSubscriber = new BigDecimal("0.15");

    @Column(name = "discount_long_stay", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal discountLongStay = new BigDecimal("0.10");

    @Column(name = "discount_max", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal discountMax = new BigDecimal("0.25");

    @Column(name = "k_late_penalty", nullable = false, precision = 4, scale = 2, updatable = false)
    private BigDecimal latePenaltyFactor = new BigDecimal("1.50");

    @Column(name = "no_show_penalty", nullable = false, precision = 10, scale = 2, updatable = false)
    private BigDecimal noShowPenalty = new BigDecimal("10.00");

    /** Utilisateur de M1 gardé par identifiant. */
    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Règle avec les valeurs par défaut du cahier des charges. */
    public PricingRule() {
    }

    @PrePersist
    void onCreate() {
        createdAt = EntityManagers.nowUtc();
    }

    /** Tarif de base (DH/h) d'une catégorie de place. */
    public BigDecimal rateFor(SpotCategory category) {
        return switch (category) {
            case STANDARD -> rateStandard;
            case PMR -> ratePmr;
            case ELECTRIQUE -> rateElectrique;
            case MOTO -> rateMoto;
        };
    }

    /** Vrai si la règle s'applique à cet instant. */
    public boolean isValidAt(LocalDateTime at) {
        return !validFrom.isAfter(at) && (validTo == null || validTo.isAfter(at));
    }

    /** Remplacée par une version plus récente. */
    public void endAt(LocalDateTime end) {
        this.validTo = end;
    }

    /** Réservé à la création d'une nouvelle version (avant persist). */
    public void identify(Long parkingId, int version, String label, LocalDateTime validFrom, Long createdBy) {
        this.parkingId = parkingId;
        this.version = version;
        this.label = label;
        this.validFrom = validFrom;
        this.createdBy = createdBy;
    }

    /** Réservé à la création d'une nouvelle version (avant persist). */
    public void setRates(BigDecimal standard, BigDecimal pmr, BigDecimal electrique, BigDecimal moto) {
        this.rateStandard = standard;
        this.ratePmr = pmr;
        this.rateElectrique = electrique;
        this.rateMoto = moto;
    }

    /** Réservé à la création d'une nouvelle version (avant persist). */
    public void setOccupancyFactors(BigDecimal low, BigDecimal normal, BigDecimal high, BigDecimal full) {
        this.coefOccupancyLow = low;
        this.coefOccupancyNormal = normal;
        this.coefOccupancyHigh = high;
        this.coefOccupancyFull = full;
    }

    /** Réservé à la création d'une nouvelle version (avant persist). */
    public void setTimeFactors(BigDecimal offPeak, BigDecimal peak, BigDecimal sundayHoliday) {
        this.coefOffPeak = offPeak;
        this.coefPeak = peak;
        this.coefSundayHoliday = sundayHoliday;
    }

    /** Réservé à la création d'une nouvelle version (avant persist). */
    public void setDiscountsAndPenalties(BigDecimal subscriber, BigDecimal longStay, BigDecimal max, BigDecimal lateFactor,
                                         BigDecimal noShow) {
        this.discountSubscriber = subscriber;
        this.discountLongStay = longStay;
        this.discountMax = max;
        this.latePenaltyFactor = lateFactor;
        this.noShowPenalty = noShow;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public int getVersion() {
        return version;
    }

    public String getLabel() {
        return label;
    }

    public LocalDateTime getValidFrom() {
        return validFrom;
    }

    public LocalDateTime getValidTo() {
        return validTo;
    }

    public BigDecimal getRateStandard() {
        return rateStandard;
    }

    public BigDecimal getRatePmr() {
        return ratePmr;
    }

    public BigDecimal getRateElectrique() {
        return rateElectrique;
    }

    public BigDecimal getRateMoto() {
        return rateMoto;
    }

    public BigDecimal getCoefOccupancyLow() {
        return coefOccupancyLow;
    }

    public BigDecimal getCoefOccupancyNormal() {
        return coefOccupancyNormal;
    }

    public BigDecimal getCoefOccupancyHigh() {
        return coefOccupancyHigh;
    }

    public BigDecimal getCoefOccupancyFull() {
        return coefOccupancyFull;
    }

    public BigDecimal getCoefOffPeak() {
        return coefOffPeak;
    }

    public BigDecimal getCoefPeak() {
        return coefPeak;
    }

    public BigDecimal getCoefSundayHoliday() {
        return coefSundayHoliday;
    }

    public BigDecimal getDiscountSubscriber() {
        return discountSubscriber;
    }

    public BigDecimal getDiscountLongStay() {
        return discountLongStay;
    }

    public BigDecimal getDiscountMax() {
        return discountMax;
    }

    public BigDecimal getLatePenaltyFactor() {
        return latePenaltyFactor;
    }

    public BigDecimal getNoShowPenalty() {
        return noShowPenalty;
    }

    public Long getCreatedBy() {
        return createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
