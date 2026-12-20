package ma.emsi.smartpark.auth.service;

import static ma.emsi.smartpark.auth.service.RegistrationService.check;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.model.Vehicle;
import ma.emsi.smartpark.auth.repository.UserRepository;
import ma.emsi.smartpark.auth.repository.VehicleRepository;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;

/** Profil de l'utilisateur et véhicules du conducteur. */
@ApplicationScoped
public class ProfileService {

    private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ().-]{8,19}");
    /** Lettres latines ou arabes et chiffres, séparés par des tirets. */
    private static final Pattern PLATE = Pattern.compile("[\\p{L}\\p{N}]+(-[\\p{L}\\p{N}]+)*");

    @Inject
    private UserRepository users;

    @Inject
    private VehicleRepository vehicles;

    public User find(long userId) {
        return users.findById(userId).orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
    }

    @Transactional
    public void update(long userId, String fullName, String phone) {
        String name = RegistrationService.validName(fullName);
        String number = blankToNull(phone);
        check(number == null || PHONE.matcher(number).matches(), "Numéro de téléphone invalide");

        User user = find(userId);
        user.setFullName(name);
        user.setPhone(number);
    }

    public List<Vehicle> vehicles(long userId) {
        return vehicles.findByUser(userId);
    }

    @Transactional
    public void addVehicle(long userId, String plate, SpotCategory category, String brand) {
        // « 12345 | a | 6 » et « 12345-A-6 » sont la même plaque
        String normalizedPlate = plate == null ? ""
                : plate.strip().replaceAll("[\\s|-]+", "-").toUpperCase(Locale.ROOT);
        String normalizedBrand = blankToNull(brand);
        check(normalizedPlate.length() <= 20 && PLATE.matcher(normalizedPlate).matches(), "Plaque invalide");
        check(category != null, "La catégorie est obligatoire");
        check(normalizedBrand == null || normalizedBrand.length() <= 60, "La marque est trop longue");

        User user = find(userId);
        if (user.getRole().getName() != RoleName.DRIVER) {
            throw new BusinessException(403, "FORBIDDEN", "Seul un conducteur peut ajouter un véhicule");
        }
        vehicles.add(new Vehicle(user, normalizedPlate, category, normalizedBrand));
    }

    @Transactional
    public void removeVehicle(long userId, long vehicleId) {
        vehicles.remove(vehicles.findByIdAndUser(vehicleId, userId)
                .orElseThrow(() -> BusinessException.notFound("Véhicule introuvable")));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
