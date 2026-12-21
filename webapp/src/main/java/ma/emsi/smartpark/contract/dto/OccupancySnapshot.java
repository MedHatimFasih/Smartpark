package ma.emsi.smartpark.contract.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Compteurs de places actives d'un parking, à un instant donné. */
public record OccupancySnapshot(
        long parkingId,
        int capacity,
        int free,
        int reserved,
        int occupied,
        int unavailable) {

    /** Taux d'occupation = (OCCUPEE + RESERVEE) / places actives, entre 0 et 1 (0 si aucune place). */
    public BigDecimal rate() {
        if (capacity == 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf((long) occupied + reserved)
                .divide(BigDecimal.valueOf(capacity), 4, RoundingMode.HALF_UP);
    }
}
