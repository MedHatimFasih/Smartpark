package ma.emsi.smartpark.payment.service;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Formule d'abonnement proposée au conducteur (valable dans tous les parkings).
 * Classe à getters (lisible par l'EL des pages) et immuable.
 */
public final class Plan implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final String label;
    private final BigDecimal price;
    private final int months;
    private final BigDecimal discount;

    public Plan(String code, String label, BigDecimal price, int months, BigDecimal discount) {
        this.code = code;
        this.label = label;
        this.price = price;
        this.months = months;
        this.discount = discount;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public int getMonths() {
        return months;
    }

    public BigDecimal getDiscount() {
        return discount;
    }
}
