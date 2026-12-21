package ma.emsi.smartpark.notification.manager.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.concurrent.ManagedScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.ManagerAlertService;
import ma.emsi.smartpark.contract.event.IncidentReported;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Reprise en cas d'échec : 3 essais au plus, arrêt au premier succès. */
@ExtendWith(MockitoExtension.class)
class IncidentAlertDispatcherTest {

    private static final IncidentReported EVENT = new IncidentReported(7L, 1L, NotificationType.SENSOR_OFFLINE,
            AlertSeverity.WARNING, "Capteur hors ligne", "Capteur C-01");

    @Mock
    private ManagedScheduledExecutorService executor;
    @Mock
    private ManagerAlertService alerts;

    @InjectMocks
    private IncidentAlertDispatcher dispatcher;

    /** Exécute la tâche tout de suite, sans attendre le délai. */
    @BeforeEach
    void runImmediately() {
        doAnswer(call -> {
            ((Runnable) call.getArgument(0)).run();
            return null;
        }).when(executor).schedule(any(Runnable.class), anyLong(), any(TimeUnit.class));
    }

    @Test
    void retriesThenSucceeds() {
        when(alerts.alert(anyLong(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("base indisponible")).thenReturn(1);
        dispatcher.onIncident(EVENT);
        verify(alerts, times(2)).alert(1L, 7L, EVENT.type(), EVENT.severity(), EVENT.title(), EVENT.message());
    }

    @Test
    void givesUpAfterThreeAttempts() {
        when(alerts.alert(anyLong(), any(), any(), any(), any(), any())).thenThrow(new IllegalStateException("panne"));
        dispatcher.onIncident(EVENT);
        verify(alerts, times(3)).alert(1L, 7L, EVENT.type(), EVENT.severity(), EVENT.title(), EVENT.message());
    }
}
