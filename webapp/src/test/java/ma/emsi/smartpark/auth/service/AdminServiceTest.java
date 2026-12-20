package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.AuditLogRepository;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private AuditLogRepository audit;

    @Mock
    private RegistrationService registration;

    @Mock
    private UserContext userContext;

    @InjectMocks
    private AdminService service;

    private final User admin = mock(User.class);
    private final User target = new User(null, "agent@exemple.test", "hash", "Agent");

    @BeforeEach
    void prepare() {
        lenient().when(userContext.currentRole()).thenReturn(RoleName.ADMIN);
        lenient().when(userContext.currentUserId()).thenReturn(1L);
        lenient().when(admin.getId()).thenReturn(1L);
        lenient().when(users.findById(1L)).thenReturn(Optional.of(admin));
        lenient().when(users.findById(2L)).thenReturn(Optional.of(target));
    }

    @ParameterizedTest
    @EnumSource(value = RoleName.class, names = {"MANAGER", "AGENT"})
    void creeUnGestionnaireOuUnAgentEtLeJournalise(RoleName role) {
        when(registration.createAccount("Nom", "a@exemple.test", "motdepasse", role)).thenReturn(target);
        service.createStaff("Nom", "a@exemple.test", "motdepasse", role);
        assertEquals("CREATE_ACCOUNT", lastAudit().getAction());
    }

    @ParameterizedTest
    @EnumSource(value = RoleName.class, names = {"ADMIN", "DRIVER"})
    void refuseDeCreerUnAdminOuUnConducteur(RoleName role) {
        assertError(400, () -> service.createStaff("Nom", "a@exemple.test", "motdepasse", role));
        verifyNoInteractions(registration);
    }

    @ParameterizedTest
    @EnumSource(value = RoleName.class, names = {"MANAGER", "DRIVER", "AGENT"})
    void refuseToutAUnAutreRoleQueAdmin(RoleName role) {
        when(userContext.currentRole()).thenReturn(role);
        assertError(403, () -> service.createStaff("Nom", "a@exemple.test", "motdepasse", RoleName.AGENT));
        assertError(403, () -> service.setEnabled(2, false));
        assertError(403, () -> service.unlock(2));
        assertError(403, service::users);
        assertError(403, service::latestAudit);
        verifyNoInteractions(registration, audit);
    }

    @Test
    void desactiveEtReactiveUnCompte() {
        service.setEnabled(2, false);
        assertFalse(target.isEnabled());
        assertEquals("DISABLE_ACCOUNT", lastAudit().getAction());
    }

    @Test
    void refuseDeSeDesactiverSoiMeme() {
        assertError(400, () -> service.setEnabled(1, false));
        verify(admin, never()).setEnabled(false);
    }

    @Test
    void debloqueUnCompte() {
        target.setLockedUntil(LocalDateTime.now().plusMinutes(10));
        target.setFailedLogins(3);
        service.unlock(2);
        assertNull(target.getLockedUntil());
        assertEquals(0, target.getFailedLogins());
    }

    private AuditLog lastAudit() {
        ArgumentCaptor<AuditLog> entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(audit).add(entry.capture());
        return entry.getValue();
    }

    private static void assertError(int status, Runnable action) {
        assertEquals(status, assertThrows(BusinessException.class, action::run).getHttpStatus());
    }
}
