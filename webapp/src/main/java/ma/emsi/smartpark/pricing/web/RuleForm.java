package ma.emsi.smartpark.pricing.web;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.pricing.model.PricingRule;
import ma.emsi.smartpark.pricing.service.dto.RuleRequest;

/**
 * Version de règle pour les pages : affichage (versions, current, selected) et brouillon d'une nouvelle version (draft).
 * Mêmes noms de propriétés que l'entité PricingRule, avec createdBy en UserRef.
 */
public class RuleForm implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private int version;
    private String label;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private BigDecimal rateStandard;
    private BigDecimal ratePmr;
    private BigDecimal rateElectrique;
    private BigDecimal rateMoto;
    private BigDecimal coefOccupancyLow;
    private BigDecimal coefOccupancyNormal;
    private BigDecimal coefOccupancyHigh;
    private BigDecimal coefOccupancyFull;
    private BigDecimal coefOffPeak;
    private BigDecimal coefPeak;
    private BigDecimal coefSundayHoliday;
    private BigDecimal discountSubscriber;
    private BigDecimal discountLongStay;
    private BigDecimal discountMax;
    private BigDecimal latePenaltyFactor;
    private BigDecimal noShowPenalty;
    private UserRef createdBy;
    private LocalDateTime createdAt;

    /** Copie d'une version existante (ou des valeurs par défaut si rule est une règle neuve). */
    public static RuleForm of(PricingRule r, UserRef author) {
        RuleForm f = new RuleForm();
        f.id = r.getId();
        f.version = r.getVersion();
        f.label = r.getLabel();
        f.validFrom = r.getValidFrom();
        f.validTo = r.getValidTo();
        f.rateStandard = r.getRateStandard();
        f.ratePmr = r.getRatePmr();
        f.rateElectrique = r.getRateElectrique();
        f.rateMoto = r.getRateMoto();
        f.coefOccupancyLow = r.getCoefOccupancyLow();
        f.coefOccupancyNormal = r.getCoefOccupancyNormal();
        f.coefOccupancyHigh = r.getCoefOccupancyHigh();
        f.coefOccupancyFull = r.getCoefOccupancyFull();
        f.coefOffPeak = r.getCoefOffPeak();
        f.coefPeak = r.getCoefPeak();
        f.coefSundayHoliday = r.getCoefSundayHoliday();
        f.discountSubscriber = r.getDiscountSubscriber();
        f.discountLongStay = r.getDiscountLongStay();
        f.discountMax = r.getDiscountMax();
        f.latePenaltyFactor = r.getLatePenaltyFactor();
        f.noShowPenalty = r.getNoShowPenalty();
        f.createdBy = author;
        f.createdAt = r.getCreatedAt();
        return f;
    }

    /** Brouillon d'une nouvelle version, à partir d'une version existante. */
    public RuleForm asDraft(LocalDateTime validFrom) {
        RuleForm d = of(new PricingRule(), null);
        d.label = null;
        d.validFrom = validFrom;
        d.rateStandard = rateStandard;
        d.ratePmr = ratePmr;
        d.rateElectrique = rateElectrique;
        d.rateMoto = rateMoto;
        d.coefOccupancyLow = coefOccupancyLow;
        d.coefOccupancyNormal = coefOccupancyNormal;
        d.coefOccupancyHigh = coefOccupancyHigh;
        d.coefOccupancyFull = coefOccupancyFull;
        d.coefOffPeak = coefOffPeak;
        d.coefPeak = coefPeak;
        d.coefSundayHoliday = coefSundayHoliday;
        d.discountSubscriber = discountSubscriber;
        d.discountLongStay = discountLongStay;
        d.discountMax = discountMax;
        d.latePenaltyFactor = latePenaltyFactor;
        d.noShowPenalty = noShowPenalty;
        return d;
    }

    public RuleRequest toRequest() {
        return new RuleRequest(label, validFrom, rateStandard, ratePmr, rateElectrique, rateMoto, coefOccupancyLow,
                coefOccupancyNormal, coefOccupancyHigh, coefOccupancyFull, coefOffPeak, coefPeak, coefSundayHoliday,
                discountSubscriber, discountLongStay, discountMax, latePenaltyFactor, noShowPenalty);
    }

    public Long getId() { return id; }
    public int getVersion() { return version; }
    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }
    public LocalDateTime getValidFrom() { return validFrom; }
    public void setValidFrom(LocalDateTime validFrom) { this.validFrom = validFrom; }
    public LocalDateTime getValidTo() { return validTo; }
    public BigDecimal getRateStandard() { return rateStandard; }
    public void setRateStandard(BigDecimal v) { this.rateStandard = v; }
    public BigDecimal getRatePmr() { return ratePmr; }
    public void setRatePmr(BigDecimal v) { this.ratePmr = v; }
    public BigDecimal getRateElectrique() { return rateElectrique; }
    public void setRateElectrique(BigDecimal v) { this.rateElectrique = v; }
    public BigDecimal getRateMoto() { return rateMoto; }
    public void setRateMoto(BigDecimal v) { this.rateMoto = v; }
    public BigDecimal getCoefOccupancyLow() { return coefOccupancyLow; }
    public void setCoefOccupancyLow(BigDecimal v) { this.coefOccupancyLow = v; }
    public BigDecimal getCoefOccupancyNormal() { return coefOccupancyNormal; }
    public void setCoefOccupancyNormal(BigDecimal v) { this.coefOccupancyNormal = v; }
    public BigDecimal getCoefOccupancyHigh() { return coefOccupancyHigh; }
    public void setCoefOccupancyHigh(BigDecimal v) { this.coefOccupancyHigh = v; }
    public BigDecimal getCoefOccupancyFull() { return coefOccupancyFull; }
    public void setCoefOccupancyFull(BigDecimal v) { this.coefOccupancyFull = v; }
    public BigDecimal getCoefOffPeak() { return coefOffPeak; }
    public void setCoefOffPeak(BigDecimal v) { this.coefOffPeak = v; }
    public BigDecimal getCoefPeak() { return coefPeak; }
    public void setCoefPeak(BigDecimal v) { this.coefPeak = v; }
    public BigDecimal getCoefSundayHoliday() { return coefSundayHoliday; }
    public void setCoefSundayHoliday(BigDecimal v) { this.coefSundayHoliday = v; }
    public BigDecimal getDiscountSubscriber() { return discountSubscriber; }
    public void setDiscountSubscriber(BigDecimal v) { this.discountSubscriber = v; }
    public BigDecimal getDiscountLongStay() { return discountLongStay; }
    public void setDiscountLongStay(BigDecimal v) { this.discountLongStay = v; }
    public BigDecimal getDiscountMax() { return discountMax; }
    public void setDiscountMax(BigDecimal v) { this.discountMax = v; }
    public BigDecimal getLatePenaltyFactor() { return latePenaltyFactor; }
    public void setLatePenaltyFactor(BigDecimal v) { this.latePenaltyFactor = v; }
    public BigDecimal getNoShowPenalty() { return noShowPenalty; }
    public void setNoShowPenalty(BigDecimal v) { this.noShowPenalty = v; }
    public UserRef getCreatedBy() { return createdBy; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
