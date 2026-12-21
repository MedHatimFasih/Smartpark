package ma.emsi.smartpark.notification.manager.service.dto;

import java.time.LocalDate;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;

/** Filtres du fil d'alertes ; null = pas de filtre. read : true = lues, false = non lues. Jours inclus, en UTC. */
public record AlertFilter(Long parkingId, NotificationType type, AlertSeverity severity, Boolean read, LocalDate from,
                          LocalDate to) {
}
