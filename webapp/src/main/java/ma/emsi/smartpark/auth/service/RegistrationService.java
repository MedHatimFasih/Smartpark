package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;

/** Création des comptes. L'inscription libre crée toujours un conducteur ; les autres rôles passent par AdminService. */
@ApplicationScoped
public class RegistrationService {

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    @Inject
    private UserRepository users;

    @Transactional
    public void registerDriver(String fullName, String email, String password) {
        createAccount(fullName, email, password, RoleName.DRIVER);
    }

    /** Crée le compte et le renvoie. E-mail déjà utilisé : erreur 409. */
    @Transactional
    public User createAccount(String fullName, String email, String password, RoleName role) {
        String name = validName(fullName);
        String normalizedEmail = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);

        check(normalizedEmail.length() <= 190 && EMAIL.matcher(normalizedEmail).matches(), "Adresse e-mail invalide");
        checkPassword(password);

        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw UserRepository.emailTaken();
        }
        User user = new User(users.findRole(role), normalizedEmail, PasswordHasher.hash(password), name);
        users.add(user);
        return user;
    }

    static void checkPassword(String password) {
        check(password != null && password.length() >= 8, "Le mot de passe doit contenir au moins 8 caractères");
        // BCrypt ignore tout ce qui dépasse 72 octets
        check(password.getBytes(StandardCharsets.UTF_8).length <= 72, "Le mot de passe est trop long");
    }

    static String validName(String fullName) {
        String name = fullName == null ? "" : fullName.strip();
        check(!name.isEmpty() && name.length() <= 120, "Le nom est obligatoire (120 caractères maximum)");
        return name;
    }

    static void check(boolean valid, String message) {
        if (!valid) {
            throw new BusinessException(400, "VALIDATION", message);
        }
    }
}
