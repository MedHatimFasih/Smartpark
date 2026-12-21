package ma.emsi.smartpark.iot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import jakarta.enterprise.event.Event;
import java.time.LocalDateTime;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.contract.IncidentService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.event.SensorStateChanged;
import ma.emsi.smartpark.iot.model.RejectReason;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.model.SensorStatus;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;
import ma.emsi.smartpark.iot.service.SensorAvailabilityService.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Scénario « capteur déconnecté » : testament MQTT "offline" publié par Mosquitto. */
@ExtendWith(MockitoExtension.class)
class SensorAvailabilityServiceTest {

    private static final String TOPIC = "smartpark/sensors/CAP-0001/availability";

    @Mock
    private SensorRepository sensors;
    @Mock
    private RejectedMessageRepository rejected;
    @Mock
    private SpotQueryService spotQuery;
    @Mock
    private IncidentService incidents;
    @Mock
    private Event<SensorStateChanged> sensorEvents;

    @InjectMocks
    private SensorAvailabilityService service;

    private Sensor sensor;

    @BeforeEach
    void setUp() {
        sensor = TestSensors.assigned(7L, "CAP-0001", 42L);
        lenient().when(sensors.findByCode("CAP-0001")).thenReturn(Optional.of(sensor));
        lenient().when(sensors.findByIdForUpdate(7L)).thenReturn(Optional.of(sensor));
        lenient().when(spotQuery.findById(42L)).thenReturn(Optional.of(
                new SpotSummary(42L, 3L, 5L, "A01", SpotCategory.STANDARD, SpotStatus.OCCUPEE, 10, true)));
    }

    @Test
    void capteurDeconnecte() {
        sensor.heartbeat(80, LocalDateTime.now());
        sensor.observe(true, LocalDateTime.now());

        assertEquals(Outcome.WENT_OFFLINE, service.onAvailability(TOPIC, "offline"));

        assertEquals(SensorStatus.OFFLINE, sensor.getStatus());
        verify(incidents).reportForSensor(eq(3L), eq(42L), eq(7L), eq(IncidentType.SENSOR_OFFLINE), anyString());
        ArgumentCaptor<SensorStateChanged> captor = ArgumentCaptor.forClass(SensorStateChanged.class);
        verify(sensorEvents).fire(captor.capture());
        assertFalse(captor.getValue().online());
        // Dernière occupation gardée, état de la place inchangé (T6)
        assertEquals(Boolean.TRUE, captor.getValue().occupied());
    }

    @Test
    void dejaHorsLignePasDeSecondIncident() {
        assertEquals(Outcome.UNCHANGED, service.onAvailability(TOPIC, "offline"));
        verify(incidents, never()).reportForSensor(anyLong(), any(), anyLong(), any(), anyString());
    }

    @Test
    void retourEnLigne() {
        assertEquals(Outcome.WENT_ONLINE, service.onAvailability(TOPIC, "online"));
        assertEquals(SensorStatus.ONLINE, sensor.getStatus());
        verify(incidents, never()).reportForSensor(anyLong(), any(), anyLong(), any(), anyString());
    }

    @Test
    void messageRetenuEfface() {
        assertEquals(Outcome.UNCHANGED, service.onAvailability(TOPIC, ""));
        verify(rejected, never()).add(any());
    }

    @Test
    void valeurInvalide() {
        assertEquals(Outcome.REJECTED, service.onAvailability(TOPIC, "peut-être"));
        assertEquals(RejectReason.INVALID_JSON, reason());
    }

    @Test
    void capteurInconnu() {
        assertEquals(Outcome.REJECTED, service.onAvailability("smartpark/sensors/CAP-9999/availability", "offline"));
        assertEquals(RejectReason.UNKNOWN_SENSOR, reason());
    }

    private RejectReason reason() {
        ArgumentCaptor<SensorRejectedMessage> captor = ArgumentCaptor.forClass(SensorRejectedMessage.class);
        verify(rejected).add(captor.capture());
        return captor.getValue().getReason();
    }
}
