package ma.emsi.smartpark.iot.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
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
import ma.emsi.smartpark.iot.model.SensorMeasurement;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.model.SensorStatus;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;
import ma.emsi.smartpark.iot.service.MeasurementIngestionService.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Réception des mesures MQTT (M4) : scénarios place libre, place occupée, message invalide, doublon.
 * Capteur CAP-0001 (id 7) associé à la place 42 (A01) du parking 3 : topic smartpark/3/spots/42/status.
 */
@ExtendWith(MockitoExtension.class)
class MeasurementIngestionServiceTest {

    private static final String TOPIC = "smartpark/3/spots/42/status";

    @Mock
    private SensorRepository sensors;
    @Mock
    private SensorMeasurementRepository measurements;
    @Mock
    private RejectedMessageRepository rejected;
    @Mock
    private SpotQueryService spotQuery;
    @Mock
    private IncidentService incidents;
    @Mock
    private Event<SensorStateChanged> sensorEvents;

    @InjectMocks
    private MeasurementIngestionService service;

    private Sensor sensor;

    @BeforeEach
    void setUp() {
        sensor = TestSensors.assigned(7L, "CAP-0001", 42L);
        lenient().when(sensors.findByCode("CAP-0001")).thenReturn(Optional.of(sensor));
        lenient().when(sensors.findById(7L)).thenReturn(Optional.of(sensor));
        lenient().when(sensors.findByIdForUpdate(7L)).thenReturn(Optional.of(sensor));
        lenient().when(measurements.occupiedSince(anyLong(), any())).thenReturn(List.of());
        spotIs(SpotStatus.LIBRE);
    }

    // ---------- Place libre ----------

    @Test
    void placeLibre() {
        assertEquals(Outcome.ACCEPTED, service.ingest(TOPIC, message(false, 80, Instant.now())));

        verify(measurements).add(any(SensorMeasurement.class));
        verify(incidents, never()).reportForSensor(anyLong(), any(), anyLong(), any(), anyString());
        assertEquals(SensorStatus.ONLINE, sensor.getStatus());
        assertEquals(Boolean.FALSE, sensor.getOccupied());
        assertEquals(80, sensor.getBattery());
        SensorStateChanged event = publishedEvent();
        assertEquals(42L, event.spotId());
        assertEquals(3L, event.parkingId());
        assertEquals(Boolean.FALSE, event.occupied());
        assertTrue(event.online());
    }

    @Test
    void signalDeVieSansChangementNePublieRien() {
        service.ingest(TOPIC, message(false, 80, Instant.now().minusSeconds(30)));
        service.ingest(TOPIC, message(false, 80, Instant.now()));

        verify(measurements, times(2)).add(any(SensorMeasurement.class));
        verify(sensorEvents, times(1)).fire(any());
    }

    // ---------- Place occupée ----------

    @Test
    void placeOccupeeApresReservationEstCoherente() {
        spotIs(SpotStatus.RESERVEE);

        assertEquals(Outcome.ACCEPTED, service.ingest(TOPIC, message(true, 80, Instant.now())));

        assertEquals(Boolean.TRUE, sensor.getOccupied());
        verify(incidents, never()).reportForSensor(anyLong(), any(), anyLong(), any(), anyString());
        assertEquals(Boolean.TRUE, publishedEvent().occupied());
    }

    @Test
    void vehiculeSurPlaceLibreCreeUnIncidentSansChangerLEtat() {
        assertEquals(Outcome.ACCEPTED, service.ingest(TOPIC, message(true, 80, Instant.now())));

        verify(incidents).reportForSensor(eq(3L), eq(42L), eq(7L), eq(IncidentType.INCONSISTENCY), anyString());
        // M4 ne connaît pas SpotStateService : l'état officiel de la place n'est jamais forcé par un capteur
    }

    @Test
    void reservationExpireeSousUnVehiculeImmobileEstSignalee() {
        spotIs(SpotStatus.RESERVEE);
        service.ingest(TOPIC, message(true, 80, Instant.now().minusSeconds(30)));
        spotIs(SpotStatus.LIBRE);
        service.ingest(TOPIC, message(true, 80, Instant.now()));

        verify(incidents, times(1)).reportForSensor(anyLong(), any(), anyLong(), eq(IncidentType.INCONSISTENCY), anyString());
    }

    @Test
    void rebondCreeUneAnomalie() {
        when(measurements.occupiedSince(anyLong(), any())).thenReturn(List.of(true, false, true, false, true, false, true));
        spotIs(SpotStatus.OCCUPEE);

        service.ingest(TOPIC, message(true, 80, Instant.now()));

        verify(incidents).reportForSensor(eq(3L), eq(42L), eq(7L), eq(IncidentType.SENSOR_ANOMALY), anyString());
    }

    @Test
    void capteurHorsLigneRevientEnLigne() {
        assertEquals(SensorStatus.OFFLINE, sensor.getStatus());
        spotIs(SpotStatus.OCCUPEE);

        service.ingest(TOPIC, message(true, 55, Instant.now()));

        assertEquals(SensorStatus.ONLINE, sensor.getStatus());
        assertTrue(publishedEvent().online());
    }

    // ---------- Doublons et ordre ----------

    @Test
    void doublonIgnore() {
        Instant ts = Instant.now();
        // Même capteur, même seconde, même valeur : déjà reçu
        when(measurements.exists(7L, LocalDateTime.ofInstant(ts, ZoneOffset.UTC).withNano(0), false)).thenReturn(true);

        assertEquals(Outcome.DUPLICATE, service.ingest(TOPIC, message(false, 80, ts)));

        verify(measurements, never()).add(any());
        assertEquals(RejectReason.DUPLICATE, rejectedReason());
        verify(sensorEvents, never()).fire(any());
    }

    @Test
    void mesureArriveeEnRetardHistoriseeSansEffet() {
        service.ingest(TOPIC, message(true, 80, Instant.now()));
        assertEquals(Outcome.OUT_OF_ORDER, service.ingest(TOPIC, message(false, 80, Instant.now().minusSeconds(20))));

        verify(measurements, times(2)).add(any());
        assertEquals(Boolean.TRUE, sensor.getOccupied());
    }

    // ---------- Messages invalides ----------

    @Test
    void jsonMalForme() {
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, "{\"sensorId\":\"CAP-0001\",\"occupied\":"));
        assertEquals(RejectReason.INVALID_JSON, rejectedReason());
    }

    @Test
    void occupiedAbsentOuPasBooleen() {
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC,
                "{\"sensorId\":\"CAP-0001\",\"occupied\":\"oui\",\"ts\":\"" + Instant.now() + "\"}"));
        assertEquals(RejectReason.INVALID_JSON, rejectedReason());
    }

    @Test
    void capteurInconnu() {
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, message("CAP-9999", true, 80, Instant.now())));
        assertEquals(RejectReason.UNKNOWN_SENSOR, rejectedReason());
    }

    @Test
    void horodatageFuturOuTropAncien() {
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, message(true, 80, Instant.now().plusSeconds(3600))));
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, message(true, 80, Instant.now().minusSeconds(3600))));
        ArgumentCaptor<SensorRejectedMessage> captor = ArgumentCaptor.forClass(SensorRejectedMessage.class);
        verify(rejected, times(2)).add(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(r -> r.getReason() == RejectReason.INVALID_TIMESTAMP));
    }

    @Test
    void batterieHorsLimites() {
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, message(true, 150, Instant.now())));
        assertEquals(RejectReason.OTHER, rejectedReason());
    }

    @Test
    void capteurPublieSurLaPlaceDUnAutre() {
        assertEquals(Outcome.REJECTED, service.ingest("smartpark/3/spots/43/status", message(true, 80, Instant.now())));
        assertEquals(RejectReason.TOPIC_MISMATCH, rejectedReason());
    }

    @Test
    void capteurSansPlace() {
        Sensor free = TestSensors.assigned(8L, "CAP-0002", null);
        when(sensors.findByCode("CAP-0002")).thenReturn(Optional.of(free));
        when(sensors.findByIdForUpdate(8L)).thenReturn(Optional.of(free));

        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, message("CAP-0002", true, 80, Instant.now())));
        assertEquals(RejectReason.TOPIC_MISMATCH, rejectedReason());
    }

    @Test
    void topicInconnu() {
        assertEquals(Outcome.REJECTED, service.ingest("smartpark/3/places/42", message(true, 80, Instant.now())));
        assertEquals(RejectReason.TOPIC_MISMATCH, rejectedReason());
    }

    @Test
    void messageTropLong() {
        String big = "{\"sensorId\":\"CAP-0001\",\"x\":\"" + "a".repeat(2000) + "\"}";
        assertEquals(Outcome.REJECTED, service.ingest(TOPIC, big));
        assertEquals(RejectReason.OTHER, rejectedReason());
    }

    @Test
    void aucunMessageInvalideNeModifieLeCapteur() {
        service.ingest(TOPIC, "pas du json");
        service.ingest(TOPIC, message(true, 80, Instant.now().plusSeconds(3600)));

        verify(measurements, never()).add(any());
        assertEquals(SensorStatus.OFFLINE, sensor.getStatus());
        assertNull(sensor.getOccupied());
        verify(sensorEvents, never()).fire(any());
    }

    // ---------- Outils ----------

    private void spotIs(SpotStatus status) {
        lenient().when(spotQuery.findById(42L)).thenReturn(Optional.of(
                new SpotSummary(42L, 3L, 5L, "A01", SpotCategory.STANDARD, status, 10, true)));
    }

    private static String message(boolean occupied, int battery, Instant ts) {
        return message("CAP-0001", occupied, battery, ts);
    }

    private static String message(String code, boolean occupied, int battery, Instant ts) {
        return "{\"sensorId\":\"" + code + "\",\"occupied\":" + occupied + ",\"battery\":" + battery + ",\"ts\":\"" + ts + "\"}";
    }

    private RejectReason rejectedReason() {
        ArgumentCaptor<SensorRejectedMessage> captor = ArgumentCaptor.forClass(SensorRejectedMessage.class);
        verify(rejected).add(captor.capture());
        return captor.getValue().getReason();
    }

    private SensorStateChanged publishedEvent() {
        ArgumentCaptor<SensorStateChanged> captor = ArgumentCaptor.forClass(SensorStateChanged.class);
        verify(sensorEvents).fire(captor.capture());
        return captor.getValue();
    }
}
