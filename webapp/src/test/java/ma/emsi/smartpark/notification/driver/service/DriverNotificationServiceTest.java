package ma.emsi.smartpark.notification.driver.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.notification.driver.model.Notification;
import ma.emsi.smartpark.notification.driver.repository.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DriverNotificationServiceTest {

    @Mock
    private NotificationRepository notifications;

    @Mock
    private UserContext userContext;

    @InjectMocks
    private DriverNotificationService service;

    @BeforeEach
    void prepare() {
        lenient().when(userContext.currentUserId()).thenReturn(3L);
        lenient().when(userContext.currentRole()).thenReturn(RoleName.DRIVER);
    }

    @Test
    void marqueSaPropreNotificationCommeLue() {
        Notification mine = new Notification(3, NotificationType.PAYMENT_SUCCEEDED, "t", "m");
        when(notifications.findById(10)).thenReturn(Optional.of(mine));
        service.markRead(10);
        assertTrue(mine.isRead());
    }

    @Test
    void neTouchePasLaNotificationDUnAutre() {
        Notification other = new Notification(4, NotificationType.PAYMENT_SUCCEEDED, "t", "m");
        when(notifications.findById(11)).thenReturn(Optional.of(other));
        when(notifications.findById(12)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class, () -> service.markRead(11)).getHttpStatus());
        assertEquals(404, assertThrows(BusinessException.class, () -> service.markRead(12)).getHttpStatus());
        assertFalse(other.isRead());
    }

    @Test
    void preferences() {
        when(notifications.mutedTypes(3)).thenReturn(Set.of(NotificationType.RESERVATION_REMINDER));
        Set<NotificationType> enabled = service.enabledTypes();
        assertFalse(enabled.contains(NotificationType.RESERVATION_REMINDER));
        assertTrue(enabled.contains(NotificationType.PAYMENT_FAILED));

        service.setEnabled(NotificationType.RESERVATION_REMINDER, false);
        verify(notifications).mute(3, NotificationType.RESERVATION_REMINDER);
        service.setEnabled(NotificationType.RESERVATION_REMINDER, true);
        verify(notifications).unmute(3, NotificationType.RESERVATION_REMINDER);
    }

    @Test
    void refuseLesTypesDuGestionnaireEtLesAutresRoles() {
        assertEquals(400, assertThrows(BusinessException.class,
                () -> service.setEnabled(NotificationType.SENSOR_OFFLINE, false)).getHttpStatus());
        assertEquals(400, assertThrows(BusinessException.class, () -> service.setEnabled(null, false)).getHttpStatus());
        when(userContext.currentRole()).thenReturn(RoleName.AGENT);
        assertEquals(403, assertThrows(BusinessException.class,
                () -> service.setEnabled(NotificationType.PAYMENT_FAILED, false)).getHttpStatus());
        verify(notifications, never()).mute(anyLong(), any());
    }
}
