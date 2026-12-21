package ma.emsi.smartpark.notification.manager.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.ManagerAlertService;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Règle du cahier des charges : alerte si occupation > 90 % (90 % pile ne suffit pas). */
@ExtendWith(MockitoExtension.class)
class OccupancyAlertServiceTest {

    @Mock
    private ParkingStructureService structure;
    @Mock
    private AlertSettingRepository settings;
    @Mock
    private ManagerAlertService alerts;

    @InjectMocks
    private OccupancyAlertService service;

    @Test
    void exactlyNinetyPercentDoesNotAlert() {
        occupied(1000, 900);
        service.check(1L);
        verify(alerts, never()).alert(anyLong(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void justAboveNinetyPercentAlerts() {
        occupied(1000, 901);
        service.check(1L);
        verify(alerts).alert(eq(1L), isNull(), eq(NotificationType.HIGH_OCCUPANCY), eq(AlertSeverity.WARNING),
                eq("Occupation élevée : 90,1 %"), anyString());
    }

    private void occupied(int capacity, int occupied) {
        when(structure.occupancy(1L)).thenReturn(
                Optional.of(new OccupancySnapshot(1L, capacity, capacity - occupied, 0, occupied, 0)));
        when(settings.effective(1L)).thenReturn(new AlertSetting());
    }
}
