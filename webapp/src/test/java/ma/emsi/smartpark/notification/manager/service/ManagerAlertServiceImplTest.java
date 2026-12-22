package ma.emsi.smartpark.notification.manager.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.model.ManagerAlert;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;
import ma.emsi.smartpark.notification.manager.repository.ManagerAlertRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Envoi d'une alerte : destinataires, type désactivé et délai anti-rafale. */
@ExtendWith(MockitoExtension.class)
class ManagerAlertServiceImplTest {

    @Mock
    private ManagerAlertRepository alerts;
    @Mock
    private AlertSettingRepository settings;
    @Mock
    private ParkingStructureService structure;
    @Mock
    private Event<AlertsCreated> created;

    @InjectMocks
    private ManagerAlertServiceImpl service;

    private final AlertSetting setting = new AlertSetting();

    @BeforeEach
    void defaults() {
        lenient().when(settings.effective(5)).thenReturn(setting);
    }

    @Test
    void everyManagerIsWarnedOrElseTheAdministrators() {
        when(structure.managerIds(5)).thenReturn(Set.of(2L, 3L), Set.of());
        when(alerts.activeAdminIds()).thenReturn(List.of(1L));
        assertEquals(2, send(null));
        verify(created).fire(new AlertsCreated(5));
        assertEquals(1, send(null));
        ArgumentCaptor<ManagerAlert> saved = ArgumentCaptor.forClass(ManagerAlert.class);
        verify(alerts, times(3)).save(saved.capture());
        assertEquals(1, saved.getValue().getUserId());
        assertEquals("Titre", saved.getValue().getMessage()); // sans texte, le titre est repris
    }

    /** Une alerte répétée est retenue, mais un nouvel incident passe toujours. */
    @Test
    void repeatedAlertWaitsUnlessItIsAnIncident() {
        lenient().when(alerts.existsSince(eq(5L), eq(NotificationType.HIGH_OCCUPANCY), any())).thenReturn(true);
        lenient().when(structure.managerIds(5)).thenReturn(Set.of(2L));
        assertEquals(0, send(null));
        assertEquals(1, send(8L));
    }

    @Test
    void disabledTypeSendsNothing() {
        setting.update(90, 90, 15, true, true, true, false, 1L, LocalDateTime.of(2026, 12, 21, 10, 0));
        assertEquals(0, send(8L));
        verifyNoInteractions(alerts, created);
        assertThrows(IllegalArgumentException.class,
                () -> service.alert(5, null, NotificationType.HIGH_OCCUPANCY, AlertSeverity.WARNING, " ", null));
    }

    private int send(Long incidentId) {
        return service.alert(5, incidentId, NotificationType.HIGH_OCCUPANCY, AlertSeverity.WARNING, "Titre", null);
    }
}
