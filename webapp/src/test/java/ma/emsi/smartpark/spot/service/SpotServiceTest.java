package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.ReservationQueryService;
import ma.emsi.smartpark.contract.SpotStateService;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.repository.SpotStatusHistoryRepository;
import ma.emsi.smartpark.spot.service.dto.ReasonRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Lecture des places, maintenance et disponibilité par catégorie. */
@ExtendWith(MockitoExtension.class)
class SpotServiceTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 26, 10, 0);

    @Mock
    private SpotRepository spots;
    @Mock
    private SpotStatusHistoryRepository history;
    @Mock
    private SpotStateService stateService;
    @Mock
    private ParkingStructureService structure;
    @Mock
    private ParkingQueryService parkingQuery;
    @Mock
    private ReservationQueryService reservations;
    @Mock
    private RequestValidator validator;
    @Mock
    private EntityManager em;

    @InjectMocks
    private SpotService service;

    private final TestUser user = new TestUser();
    private final Spot free = withId(new Spot(2L, "A01", SpotCategory.STANDARD, 10), 7);
    private final Spot occupied = withId(new Spot(2L, "A02", SpotCategory.STANDARD, 10), 8);
    private final Spot broken = withId(new Spot(2L, "A03", SpotCategory.STANDARD, 10), 9);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        user.is(RoleName.MANAGER, 5L);
        occupied.applyStatus(SpotStatus.OCCUPEE);
        broken.applyStatus(SpotStatus.INDISPONIBLE);
        lenient().when(structure.parkingIdOfZone(2)).thenReturn(Optional.of(5L));
        lenient().when(structure.activeZones(5)).thenReturn(List.of(new ZoneSummary(2, 5, "A", "Zone A", 0)));
        lenient().when(spots.findActiveByZones(List.of(2L), null, null)).thenReturn(List.of(free, occupied, broken));
        lenient().when(spots.findById(7)).thenReturn(Optional.of(free));
    }

    @Test
    void availabilityNowCountsFreeSpots() {
        parkingExists();
        user.is(RoleName.DRIVER);
        assertEquals(List.of(new SpotService.Availability(2, "A", "Zone A", SpotCategory.STANDARD, 1, 3)), service.availability(5));
    }

    /** Une place occupée maintenant peut être libre demain ; une place réservée sur le créneau ou en panne, non. */
    @Test
    void availabilityOnASlotUsesTheReservations() {
        parkingExists();
        when(reservations.findBusySpots(List.of(7L, 8L, 9L), START, START.plusHours(1))).thenReturn(Set.of(7L));
        assertEquals(1, service.availability(5, START, START.plusHours(1)).get(0).free());
        when(reservations.findBusySpots(List.of(7L, 8L, 9L), START, START.plusHours(1))).thenReturn(Set.of());
        assertEquals(2, service.availability(5, START, START.plusHours(1)).get(0).free());
    }

    @Test
    void wrongSlotOrUnknownParkingIsRefused() {
        assertEquals("VALIDATION_ERROR", code(() -> service.availability(5, START, null)));
        assertEquals("VALIDATION_ERROR", code(() -> service.availability(5, START, START)));
        assertEquals("NOT_FOUND", code(() -> service.availability(5, START, START.plusHours(1))));
    }

    @Test
    void onlyTheManagerPutsASpotInMaintenance() {
        service.startMaintenance(7, new ReasonRequest(" Peinture "));
        verify(stateService).changeStatus(7, SpotStatus.INDISPONIBLE, StatusSource.MANAGER, "Peinture");
        service.endMaintenance(7, new ReasonRequest("Fini"));
        verify(stateService).changeStatus(7, SpotStatus.LIBRE, StatusSource.MANAGER, "Fini");
        user.is(RoleName.AGENT, 5L);
        assertEquals("FORBIDDEN", code(() -> service.startMaintenance(7, new ReasonRequest("x"))));
        assertEquals("NOT_FOUND", code(() -> service.startMaintenance(99, new ReasonRequest("x"))));
    }

    @Test
    void staffReadsOnlyItsParking() {
        user.is(RoleName.AGENT, 5L);
        assertEquals(3, service.list(5, null, null, null).size());
        assertEquals(free, service.findByNumber(5, " a01 ").orElseThrow());
        assertTrue(service.findByNumber(5, " ").isEmpty());
        assertEquals(Set.of(7L), service.spotsById(Arrays.asList(7L, null, 99L)).keySet());
        service.list(5, 3L, null, null); // zone d'un autre parking : rien
        verify(spots).findActiveByZones(List.of(), null, null);
        service.history(7, 9999);
        verify(history).findBySpot(7, 500);

        user.is(RoleName.AGENT, 6L);
        assertEquals("FORBIDDEN", code(() -> service.get(7)));
        user.is(RoleName.DRIVER);
        assertEquals("FORBIDDEN", code(() -> service.list(5, null, null, null)));
    }

    @Test
    void readsNamesAndSensorCodes() {
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        List<Object[]> people = List.<Object[]>of(new Object[] {8, "Sara", "sara@exemple.test"});
        List<Object[]> sensors = List.<Object[]>of(new Object[] {4, "CAP-01"});
        when(query.getResultList()).thenReturn(people, sensors);
        assertEquals("Sara", service.users(Arrays.asList(8L, null)).get(8L).getFullName());
        assertEquals(Map.of(4L, "CAP-01"), service.sensorCodes(List.of(4L)));
        assertNull(service.users(Arrays.asList((Long) null)).get(null)); // auteur null = système, sans erreur
        assertTrue(service.sensorCodes(List.of()).isEmpty());
    }

    private void parkingExists() {
        when(parkingQuery.findById(5)).thenReturn(Optional.of(new ParkingSummary(5, "P", "Rue", 33.5, -7.5, 1)));
    }
}
