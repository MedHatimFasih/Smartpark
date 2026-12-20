package ma.emsi.smartpark.notification.driver.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.dto.ReservationSummary;
import ma.emsi.smartpark.notification.driver.repository.NotificationRepository;

/** Rappel d'expiration : prévient le conducteur 15 min avant la fin de son créneau, une seule fois. */
@ApplicationScoped
public class ReminderService {

    static final Duration BEFORE_END = Duration.ofMinutes(15);

    @Inject
    private ReservationQueryService reservations;

    @Inject
    private NotificationRepository notifications;

    @Inject
    private NotificationService sender;

    /** Renvoie le nombre de rappels envoyés. */
    @Transactional
    public int sendDueReminders() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        int sent = 0;
        for (ReservationSummary reservation : reservations.findEndingBetween(now, now.plus(BEFORE_END))) {
            if (notifications.markReminded(reservation.id(), now)) {
                long minutes = Math.max(1, (Duration.between(now, reservation.end()).getSeconds() + 59) / 60);
                sender.notifyUser(reservation.userId(), NotificationType.RESERVATION_REMINDER,
                        "Votre réservation se termine bientôt",
                        "Votre créneau se termine dans " + minutes + " min. Pensez à libérer la place à temps.");
                sent++;
            }
        }
        return sent;
    }
}
