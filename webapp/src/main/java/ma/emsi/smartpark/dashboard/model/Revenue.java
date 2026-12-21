package ma.emsi.smartpark.dashboard.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Revenus nets : 30 derniers jours et 12 derniers mois (date = premier du mois), jour du Maroc, jours vides compris. */
public record Revenue(List<Point> daily, List<Point> monthly) {

    public record Point(LocalDate date, BigDecimal amount) {
    }
}
