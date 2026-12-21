package ma.emsi.smartpark.iot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorStatus;
import ma.emsi.smartpark.iot.repository.SensorRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Scénario « capteur déconnecté » sans testament : silence de plus de 90 s. */
@ExtendWith(MockitoExtension.class)
class SensorHealthServiceTest {

    @Mock
    private SensorRepository sensors;
    @Mock
    private SpotQueryService spotQuery;
    @Mock
    private IncidentService incidents;
    @Mock
    private IotSettings settings;
    @Mock
    private Event<SensorStateChanged> sensorEvents;

    @InjectMocks
    private SensorHealthService service;

    @Test
    void capteurSilencieuxPasseHorsLigne() {
        Sensor sensor = TestSensors.assigned(7L, "CAP-0001", 42L);
        sensor.heartbeat(80, LocalDateTime.now().minusMinutes(5));
        when(settings.offlineSeconds()).thenReturn(90);
        when(sensors.findSilentSince(any())).thenReturn(List.of(sensor));
        when(spotQuery.findById(42L)).thenReturn(Optional.of(
                new SpotSummary(42L, 3L, 5L, "A01", SpotCategory.STANDARD, SpotStatus.LIBRE, 10, true)));

        assertEquals(1, service.markSilentSensorsOffline());

        assertEquals(SensorStatus.OFFLINE, sensor.getStatus());
        verify(incidents).reportForSensor(eq(3L), eq(42L), eq(7L), eq(IncidentType.SENSOR_OFFLINE), anyString());
        verify(sensorEvents).fire(any(SensorStateChanged.class));
    }
}
