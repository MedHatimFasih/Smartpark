package ma.emsi.smartpark.parking.service;

import static ma.emsi.smartpark.TestUser.code;
import static ma.emsi.smartpark.TestUser.withId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.TestUser;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.model.StaffRole;
import ma.emsi.smartpark.parking.repository.ParkingRepository;
import ma.emsi.smartpark.parking.repository.ParkingStaffRepository;
import ma.emsi.smartpark.parking.service.dto.StaffRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Personnel d'un parking : seul un compte actif, du bon rôle et pas encore affecté est accepté. */
@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    @Mock
    private ParkingRepository parkings;
    @Mock
    private ParkingStaffRepository staff;
    @Mock
    private ParkingService parkingService;
    @Mock
    private RequestValidator validator;
    @Mock
    private EntityManager em;

    @InjectMocks
    private StaffService service;

    private final TestUser user = new TestUser();
    private final Parking parking = withId(new Parking("P", "Rue", BigDecimal.ONE, BigDecimal.ONE, null, 1L), 5);
    private final StaffRequest agent = new StaffRequest(8L, StaffRole.AGENT);

    @BeforeEach
    void connect() {
        user.connectTo(service);
        lenient().when(parkings.findById(5)).thenReturn(Optional.of(parking));
    }

    @Test
    void assignsAnActiveAccountOnce() {
        account("AGENT", 1); // MySQL peut rendre 1 au lieu de true
        when(staff.save(any())).thenAnswer(call -> call.getArgument(0));
        ParkingStaff saved = service.assign(5, agent);
        assertEquals(8L, saved.getUserId());
        assertEquals(TestUser.ID, saved.getAssignedBy());
        when(staff.find(8, 5)).thenReturn(Optional.of(saved));
        assertEquals("ALREADY_ASSIGNED", code(() -> service.assign(5, agent)));
        service.unassign(5, 8);
        verify(staff).delete(saved);
    }

    @Test
    void wrongRoleOrDisabledAccountIsRefused() {
        account("DRIVER", true);
        assertEquals("ROLE_MISMATCH", code(() -> service.assign(5, agent)));
        account("AGENT", false);
        assertEquals("ACCOUNT_DISABLED", code(() -> service.assign(5, agent)));
        when(staff.findAccountRole(8)).thenReturn(Optional.empty());
        assertEquals("NOT_FOUND", code(() -> service.assign(5, agent)));
        verify(staff, never()).save(any());
    }

    @Test
    void onlyTheAdministratorAssigns() {
        user.is(RoleName.MANAGER, 5L);
        assertEquals("FORBIDDEN", code(() -> service.assign(5, agent)));
        assertEquals("FORBIDDEN", code(() -> service.unassign(5, 8)));
        assertEquals("FORBIDDEN", code(() -> service.assignableUsers(RoleName.AGENT)));
        service.list(5);
        user.is(RoleName.DRIVER);
        assertEquals("FORBIDDEN", code(() -> service.list(5)));
    }

    @Test
    void readsNamesOfTheAccounts() {
        Query query = mock(Query.class);
        when(em.createNativeQuery(anyString())).thenReturn(query);
        lenient().when(query.setParameter(anyInt(), any())).thenReturn(query);
        List<Object[]> rows = List.<Object[]>of(new Object[] {8, "Sara", "sara@exemple.test"});
        when(query.getResultList()).thenReturn(rows);
        assertEquals("Sara", service.users(List.of(8L)).get(8L).getFullName());
        assertEquals("sara@exemple.test", service.assignableUsers(null).get(0).getEmail());
        assertTrue(service.users(List.of()).isEmpty());
    }

    private void account(String role, Object enabled) {
        when(staff.findAccountRole(8)).thenReturn(Optional.of(new Object[] {role, enabled}));
    }
}
