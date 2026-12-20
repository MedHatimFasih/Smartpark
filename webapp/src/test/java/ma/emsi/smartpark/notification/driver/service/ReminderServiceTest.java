package ma.emsi.smartpark.notification.driver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.dto.ReservationSummary;
import ma.emsi.smartpark.notification.driver.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReminderServiceTest {

    @Mock
    private ReservationQueryService reservations;

    @Mock
    private NotificationRepository notifications;

    @Mock
    private NotificationService sender;

    @InjectMocks
    private ReminderService service;

    @Test
    void chercheLesFinsDansLesQuinzeMinutesEtNePrevientQuUneFois() {
        LocalDateTime end = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10);
        ReservationSummary first = new ReservationSummary(1, 3, 76, end.minusHours(2), end, ReservationStatus.EN_COURS);
        ReservationSummary already = new ReservationSummary(2, 4, 77, end.minusHours(2), end, ReservationStatus.CONFIRMEE);
        ArgumentCaptor<LocalDateTime> from = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        when(reservations.findEndingBetween(from.capture(), to.capture())).thenReturn(List.of(first, already));
        when(notifications.markReminded(eq(1L), any())).thenReturn(true);
        when(notifications.markReminded(eq(2L), any())).thenReturn(false);

        assertEquals(1, service.sendDueReminders());

        assertEquals(Duration.ofMinutes(15), Duration.between(from.getValue(), to.getValue()));
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(sender).notifyUser(eq(3L), eq(NotificationType.RESERVATION_REMINDER), anyString(), message.capture());
        assertTrue(message.getValue().contains("10 min"), message.getValue());
        verify(sender, never()).notifyUser(eq(4L), any(), anyString(), anyString());
    }

    @Test
    void rienAEnvoyer() {
        when(reservations.findEndingBetween(any(), any())).thenReturn(List.of());
        assertEquals(0, service.sendDueReminders());
        verify(sender, never()).notifyUser(anyLong(), any(), anyString(), anyString());
    }
}
