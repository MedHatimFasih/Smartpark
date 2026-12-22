package ma.emsi.smartpark.notification.manager.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;
import ma.emsi.smartpark.notification.manager.repository.ManagerAlertRepository;
import ma.emsi.smartpark.notification.manager.service.dto.AlertFilter;
import ma.emsi.smartpark.notification.manager.service.dto.AlertSettingRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Alertes du gestionnaire : seulement les siennes, et réglages par parking. */
@ExtendWith(MockitoExtension.class)
class AlertServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Mock
    private ManagerAlertRepository alerts;
    @Mock
    private AlertSettingRepository settings;
    @Mock
    private RequestValidator validator;

    @InjectMocks
    private AlertService service;

    private final TestUser user = new TestUser();

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 5L);
    }

    /** Un gestionnaire retiré d'un parking ne voit plus ses anciennes alertes. */
    @Test
    void alertsOfAFormerParkingAreHidden() {
        ManagerAlert mine = alert(TestUser.ID, 5);
        when(alerts.findForUser(TestUser.ID)).thenReturn(List.of(mine, alert(TestUser.ID, 6)));
        assertEquals(List.of(mine), service.feed());
        AlertFilter filter = new AlertFilter(5L, null, null, null, null, null);
        when(alerts.search(TestUser.ID, filter)).thenReturn(List.of(mine));
        assertEquals(List.of(mine), service.search(filter));
        assertEquals("FORBIDDEN", code(() -> service.search(new AlertFilter(6L, null, null, null, null, null))));
        assertEquals("VALIDATION_ERROR", code(() -> service.search(
                new AlertFilter(null, null, null, null, NOW.toLocalDate(), NOW.toLocalDate().minusDays(1)))));
    }

    @Test
    void onlyItsOwnerMarksAnAlertAsRead() {
        ManagerAlert mine = alert(TestUser.ID, 5);
        ManagerAlert other = alert(99, 5);
        when(alerts.findById(1)).thenReturn(Optional.of(mine));
        when(alerts.findById(2)).thenReturn(Optional.of(other));
        service.markRead(1);
        assertTrue(mine.isRead());
        assertEquals("FORBIDDEN", code(() -> service.markRead(2)));
        assertFalse(other.isRead());
        assertEquals("NOT_FOUND", code(() -> service.markRead(3)));
        when(alerts.markAllRead(TestUser.ID)).thenReturn(4);
        assertEquals(4, service.markAllRead());
        user.is(RoleName.AGENT, 5L);
        assertEquals("FORBIDDEN", code(() -> service.feed()));
    }

    @Test
    void settingsOfAParkingAreSavedByItsManager() {
        AlertSettingRequest request = new AlertSettingRequest(80, 60, 5, false, true, true, true);
        when(settings.save(any())).thenAnswer(call -> call.getArgument(0));
        AlertSetting saved = service.save(5L, request);
        assertEquals(5L, saved.getParkingId());
        assertEquals(80, saved.getOccupancyThreshold());
        assertFalse(saved.isEnabled(NotificationType.SENSOR_OFFLINE));
        assertEquals("FORBIDDEN", code(() -> service.save(6L, request)));
        assertEquals("FORBIDDEN", code(() -> service.save(null, request))); // réglage général : administrateur
        assertEquals("FORBIDDEN", code(() -> service.setting(6L)));
        when(settings.effective(5)).thenReturn(saved);
        assertSame(saved, service.setting(5L));
        assertEquals(90, service.setting(null).getOccupancyThreshold()); // valeur du cahier des charges
    }

    private static ManagerAlert alert(long userId, long parkingId) {
        return new ManagerAlert(userId, parkingId, null, NotificationType.HIGH_OCCUPANCY, AlertSeverity.WARNING, "Titre", "Texte", NOW);
    }
}
