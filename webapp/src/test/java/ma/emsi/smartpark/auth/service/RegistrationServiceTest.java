package ma.emsi.smartpark.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import ma.emsi.smartpark.auth.model.Role;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    @Mock
    private UserRepository users;

    @InjectMocks
    private RegistrationService service;

    @Test
    void creeUnConducteurAvecMotDePasseHache() {
        Role driver = new Role();
        when(users.findByEmail("sara@exemple.test")).thenReturn(Optional.empty());
        when(users.findRole(RoleName.DRIVER)).thenReturn(driver);

        service.registerDriver("  Sara Test ", " Sara@Exemple.TEST ", "motdepasse");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).add(saved.capture());
        assertSame(driver, saved.getValue().getRole());
        assertEquals("Sara Test", saved.getValue().getFullName());
        assertEquals("sara@exemple.test", saved.getValue().getEmail());
        assertTrue(saved.getValue().isEnabled());
        assertTrue(PasswordHasher.matches("motdepasse", saved.getValue().getPasswordHash()));
    }

    @Test
    void refuseUnEmailDejaUtilise() {
        when(users.findByEmail("sara@exemple.test"))
                .thenReturn(Optional.of(new User(new Role(), "sara@exemple.test", "hash", "Sara")));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.registerDriver("Sara", "sara@exemple.test", "motdepasse"));

        assertEquals(409, error.getHttpStatus());
        verify(users, never()).add(any());
    }

    @ParameterizedTest
    @CsvSource({
            "'  ', a@exemple.test, motdepasse",
            ", a@exemple.test, motdepasse",
            "Sara, pas-un-email, motdepasse",
            "Sara, , motdepasse",
            "Sara, a@exemple.test, 1234567",
            "Sara, a@exemple.test, ",
    })
    void refuseLesDonneesInvalides(String name, String email, String password) {
        assertInvalid(name, email, password);
    }

    @Test
    void refuseUnMotDePasseDePlusDe72Octets() {
        assertInvalid("Sara", "a@exemple.test", "é".repeat(37));
    }

    private void assertInvalid(String name, String email, String password) {
        BusinessException error = assertThrows(BusinessException.class,
                () -> service.registerDriver(name, email, password));
        assertEquals(400, error.getHttpStatus());
        verify(users, never()).add(any());
    }
}
