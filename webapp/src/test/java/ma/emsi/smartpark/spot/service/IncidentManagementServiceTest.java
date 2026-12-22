package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.model.IncidentStatus;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.repository.IncidentRepository;
import ma.emsi.smartpark.spot.repository.SpotRepository;
import ma.emsi.smartpark.spot.service.dto.CloseIncidentRequest;
import ma.emsi.smartpark.spot.service.dto.IncidentRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Suivi des incidents : l'agent déclare, le gestionnaire prend en charge et clôture. */
@ExtendWith(MockitoExtension.class)
class IncidentManagementServiceTest {

    @Mock
    private IncidentRepository incidents;
    @Mock
    private IncidentServiceImpl reporter;
    @Mock
    private SpotRepository spots;
    @Mock
    private SpotService spotService;
    @Mock
    private RequestValidator validator;

    @InjectMocks
    private IncidentManagementService service;

    private final TestUser user = new TestUser();
    private final Incident incident = withId(new Incident(5L, 7L, null, null, IncidentType.OTHER, "Vitre cassée", 8L), 3);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        lenient().when(incidents.findById(3)).thenReturn(Optional.of(incident));
        lenient().when(incidents.findByIdForUpdate(3)).thenReturn(Optional.of(incident));
    }

    @Test
    void onlyAnAgentOfTheParkingReports() {
        IncidentRequest request = new IncidentRequest(5L, 7L, IncidentType.OTHER, "Vitre cassée");
        user.is(RoleName.MANAGER, 5L);
        assertEquals("FORBIDDEN", code(() -> service.report(request)));
        user.is(RoleName.AGENT, 6L);
        assertEquals("FORBIDDEN", code(() -> service.report(request)));

        user.is(RoleName.AGENT, 5L);
        Spot spot = new Spot(2L, "A01", SpotCategory.STANDARD, 0);
        when(spots.findById(7)).thenReturn(Optional.of(spot));
        when(spotService.parkingOf(spot)).thenReturn(6L, 5L);
        assertEquals("VALIDATION_ERROR", code(() -> service.report(request))); // place d'un autre parking
        when(reporter.create(5, 7L, null, null, IncidentType.OTHER, "Vitre cassée")).thenReturn(3L);
        assertSame(incident, service.report(request));
    }

    @Test
    void managerTakesChargeThenClosesOnce() {
        user.is(RoleName.MANAGER, 5L);
        assertEquals(IncidentStatus.IN_PROGRESS, service.takeCharge(3).getStatus());
        assertEquals(TestUser.ID, incident.getAssignedTo());
        assertEquals("Réparée", service.close(3, new CloseIncidentRequest(" Réparée ")).getResolution());
        assertEquals("INCIDENT_CLOSED", code(() -> service.close(3, new CloseIncidentRequest("x"))));
        assertEquals("INCIDENT_CLOSED", code(() -> service.takeCharge(3)));
    }

    @Test
    void agentOrOtherManagerCannotClose() {
        user.is(RoleName.AGENT, 5L);
        assertSame(incident, service.get(3));
        assertEquals("FORBIDDEN", code(() -> service.close(3, new CloseIncidentRequest("x"))));
        user.is(RoleName.MANAGER, 6L);
        assertEquals("FORBIDDEN", code(() -> service.takeCharge(3)));
        assertEquals("FORBIDDEN", code(() -> service.get(3)));
        assertEquals("FORBIDDEN", code(() -> service.list(5L, null, null, null, 10)));
        assertFalse(incident.isClosed());
    }

    @Test
    void listIsLimitedToTheParkingsOfTheUser() {
        service.list(null, null, null, null, 0);
        verify(incidents).search(null, null, null, null, 1);
        user.is(RoleName.MANAGER, 5L, 6L);
        service.list(null, IncidentStatus.OPEN, null, "x", 9999);
        verify(incidents).search(Set.of(5L, 6L), IncidentStatus.OPEN, null, "x", 500);
        service.list(6L, null, null, null, 10);
        verify(incidents).search(Set.of(6L), null, null, null, 10);
    }
}
