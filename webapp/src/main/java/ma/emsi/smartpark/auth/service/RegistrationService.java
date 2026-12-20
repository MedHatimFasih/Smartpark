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

/** Inscription libre : crée toujours un conducteur. Les autres rôles sont créés par l'administrateur. */
@ApplicationScoped
public class RegistrationService {

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    @Inject
    private UserRepository users;

    @Transactional
    public void registerDriver(String fullName, String email, String password) {
        String name = fullName == null ? "" : fullName.strip();
        String normalizedEmail = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);

        check(!name.isEmpty() && name.length() <= 120, "Le nom est obligatoire (120 caractères maximum)");
        check(normalizedEmail.length() <= 190 && EMAIL.matcher(normalizedEmail).matches(), "Adresse e-mail invalide");
        check(password != null && password.length() >= 8, "Le mot de passe doit contenir au moins 8 caractères");
        // BCrypt ignore tout ce qui dépasse 72 octets
        check(password.getBytes(StandardCharsets.UTF_8).length <= 72, "Le mot de passe est trop long");

        if (users.findByEmail(normalizedEmail).isPresent()) {
            throw UserRepository.emailTaken();
        }
        users.add(new User(users.findRole(RoleName.DRIVER), normalizedEmail, PasswordHasher.hash(password), name));
    }

    private static void check(boolean valid, String message) {
        if (!valid) {
            throw new BusinessException(400, "VALIDATION", message);
        }
    }
}
