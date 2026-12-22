package ma.emsi.smartpark.iot.service;

import static ma.emsi.smartpark.TestUser.code;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorAssignment;
import ma.emsi.smartpark.iot.repository.RejectedMessageRepository;
import ma.emsi.smartpark.iot.repository.SensorAssignmentRepository;
import ma.emsi.smartpark.iot.repository.SensorMeasurementRepository;
import ma.emsi.smartpark.iot.repository.SensorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Capteurs : un seul par place, et chaque gestionnaire dans ses parkings. */
@ExtendWith(MockitoExtension.class)
class SensorServiceTest {

    @Mock
    private SensorRepository sensors;
    @Mock
    private SensorAssignmentRepository assignments;
    @Mock
    private SensorMeasurementRepository measurements;
    @Mock
    private RejectedMessageRepository rejected;
    @Mock
    private SpotQueryService spotQuery;

    @InjectMocks
    private SensorService service;

    private final TestUser user = new TestUser();
    private final Sensor sensor = TestSensors.assigned(4L, "CAP-01", 7L);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 5L);
        lenient().when(spotQuery.findById(7)).thenReturn(Optional.of(spot(7, 5)));
        lenient().when(spotQuery.findById(8)).thenReturn(Optional.of(spot(8, 5)));
        lenient().when(sensors.findById(4)).thenReturn(Optional.of(sensor));
        lenient().when(sensors.findByIdForUpdate(4)).thenReturn(Optional.of(sensor));
    }

    @Test
    void codeIsCleanAndUnique() {
        when(sensors.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals("CAP-02", service.register(" cap-02 ").getCode());
        when(sensors.findByCode("CAP-02")).thenReturn(Optional.of(sensor));
        assertEquals("SENSOR_CODE_TAKEN", code(() -> service.register("cap-02")));
        assertEquals("VALIDATION_ERROR", code(() -> service.register(null)));
        assertEquals("VALIDATION_ERROR", code(() -> service.register("a b")));
    }

    @Test
    void movingASensorClosesItsOldAssignment() {
        SensorAssignment old = new SensorAssignment(sensor, 7L, 2L);
        when(assignments.findCurrent(4)).thenReturn(Optional.of(old));
        assertEquals(8L, service.assign(4, 8).getSpotId());
        assertTrue(old.getUnassignedAt() != null);
        verify(assignments).add(any(SensorAssignment.class));
        assertNull(service.unassign(4).getSpotId());
        service.unassign(4); // déjà libre : rien à faire
        verify(assignments, times(2)).findCurrent(4);
    }

    @Test
    void aSpotHasOnlyOneSensor() {
        when(sensors.findBySpot(8)).thenReturn(Optional.of(TestSensors.assigned(9L, "CAP-09", 8L)));
        assertEquals("SPOT_HAS_SENSOR", code(() -> service.assign(4, 8)));
        assertSame(sensor, service.assign(4, 7)); // déjà sur cette place
        assertEquals("NOT_FOUND", code(() -> service.assign(4, 99)));
        assertEquals(7L, sensor.getSpotId());
        verify(assignments, never()).add(any());
    }

    @Test
    void otherManagersSeeNothing() {
        user.is(RoleName.MANAGER, 6L);
        assertEquals("FORBIDDEN", code(() -> service.get(4)));
        assertEquals("FORBIDDEN", code(() -> service.unassign(4)));
        assertEquals("FORBIDDEN", code(() -> service.list(5, true)));
        assertEquals("FORBIDDEN", code(() -> service.rejectedMessages(null, 10)));
        user.is(RoleName.AGENT, 5L);
        assertEquals("FORBIDDEN", code(() -> service.register("CAP-02")));
    }

    @Test
    void listsSensorsAndSpotsWithoutOne() {
        Sensor stock = TestSensors.assigned(5L, "CAP-05", null);
        when(spotQuery.findByParking(5, null)).thenReturn(List.of(spot(7, 5), spot(8, 5)));
        when(sensors.findBySpots(any())).thenReturn(List.of(sensor));
        when(sensors.findUnassigned()).thenReturn(List.of(stock));
        assertEquals(List.of(sensor), service.list(5, false));
        assertEquals(List.of(sensor, stock), service.list(5, true));
        assertEquals(List.of(8L), service.spotsWithoutSensor(5).stream().map(SpotSummary::id).toList());
        assertEquals(Set.of(7L, 8L), service.spotsOf(5).keySet());
    }

    @Test
    void historyIsLimited() {
        service.measurements(4, 9999);
        verify(measurements).findLatest(4, 500);
        service.rejectedMessages(4L, 0);
        verify(rejected).findLatest(4L, 1);
        service.assignments(4);
        verify(assignments).findBySensor(4);
    }

    private static SpotSummary spot(long id, long parkingId) {
        return new SpotSummary(id, parkingId, 2, "A0" + id, SpotCategory.STANDARD, SpotStatus.LIBRE, 0, true);
    }
}
