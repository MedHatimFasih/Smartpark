package ma.emsi.smartpark.spot.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.enterprise.event.Event;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.IncidentType;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.event.IncidentReported;
import ma.emsi.smartpark.spot.model.Incident;
import ma.emsi.smartpark.spot.repository.IncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Création d'un incident : pas de doublon ouvert, alerte publiée. */
@ExtendWith(MockitoExtension.class)
class IncidentServiceImplTest {

    @Mock
    private IncidentRepository incidents;
    @Mock
    private Event<IncidentReported> reported;

    @InjectMocks
    private IncidentServiceImpl service;

    @BeforeEach
    void prepare() {
        new TestUser().connectTo(service);
        lenient().when(incidents.save(any())).thenAnswer(call -> withId(call.<Incident>getArgument(0), 3));
    }

    @Test
    void newIncidentIsPublishedForTheAlerts() {
        assertEquals(3, service.report(5, 7L, IncidentType.UNAUTHORIZED_ACCESS, "  Voiture inconnue "));
        verify(reported).fire(new IncidentReported(3, 5, NotificationType.ACCESS_REFUSED, AlertSeverity.CRITICAL, "Accès refusé", "Voiture inconnue"));
        service.reportForSensor(5, null, 4, IncidentType.SENSOR_OFFLINE, "x".repeat(600));
        verify(reported).fire(new IncidentReported(3, 5, NotificationType.SENSOR_OFFLINE, AlertSeverity.WARNING, "Capteur hors ligne", "x".repeat(500)));
    }

    @Test
    void sameOpenIncidentIsNotCreatedTwice() {
        Incident open = withId(new Incident(5L, 7L, null, null, IncidentType.OTHER, "x", null), 9);
        when(incidents.findOpen(7, IncidentType.OTHER)).thenReturn(Optional.of(open));
        assertEquals(9, service.report(5, 7L, IncidentType.OTHER, "encore"));
        verify(incidents, never()).save(any());
        verifyNoInteractions(reported);
    }

    @Test
    void typeAndDescriptionAreMandatory() {
        assertEquals("VALIDATION_ERROR", code(() -> service.report(5, 7L, null, "x")));
        assertEquals("VALIDATION_ERROR", code(() -> service.report(5, 7L, IncidentType.OTHER, " ")));
    }
}
