package ma.emsi.smartpark.spot.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;

/** Ligne d'historique renvoyée par l'API. */
public record HistoryResponse(SpotStatus oldStatus, SpotStatus newStatus, StatusSource source, String reason,
                              Long changedBy, LocalDateTime changedAt) {

    public static HistoryResponse of(SpotStatusHistory h) {
        return new HistoryResponse(h.getOldStatus(), h.getNewStatus(), h.getSource(), h.getReason(), h.getChangedBy(),
                h.getChangedAt());
    }
}
