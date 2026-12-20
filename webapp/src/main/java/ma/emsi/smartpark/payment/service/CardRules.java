package ma.emsi.smartpark.payment.service;

import java.time.LocalDate;
import java.time.YearMonth;
import ma.emsi.smartpark.common.error.BusinessException;

/** Contrôles de la carte saisie (sans état, testable). Seuls les 4 derniers chiffres sont gardés. */
public final class CardRules {

    private CardRules() {
    }

    /** Chiffres seuls (espaces et tirets retirés). */
    public static String digits(String cardNumber) {
        return cardNumber == null ? "" : cardNumber.replaceAll("[\\s-]", "");
    }

    public static boolean isWellFormed(String digits) {
        return digits.matches("\\d{13,19}");
    }

    public static String last4(String cardNumber) {
        String d = digits(cardNumber);
        return d.length() >= 4 && d.chars().allMatch(Character::isDigit) ? d.substring(d.length() - 4) : null;
    }

    /** Numéro, titulaire et date d'expiration MM/AA non dépassée. Erreur 400 sinon. */
    public static void check(String cardNumber, String holder, String expiry, LocalDate today) {
        if (!isWellFormed(digits(cardNumber))) {
            throw invalid("Numéro de carte invalide (13 à 19 chiffres)");
        }
        if (holder == null || holder.isBlank() || holder.trim().length() > 80) {
            throw invalid("Nom du titulaire obligatoire");
        }
        if (expiry == null || !expiry.trim().matches("(0[1-9]|1[0-2])/\\d{2}")) {
            throw invalid("Date d'expiration au format MM/AA");
        }
        String[] parts = expiry.trim().split("/");
        YearMonth end = YearMonth.of(2000 + Integer.parseInt(parts[1]), Integer.parseInt(parts[0]));
        if (end.isBefore(YearMonth.from(today))) {
            throw invalid("Carte expirée");
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(400, "VALIDATION_ERROR", message);
    }
}
