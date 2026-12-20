package ma.emsi.smartpark.notification.driver.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.notification.driver.repository.FavoriteParkingRepository;

/** Parkings favoris : alerte quand un favori complet retrouve une place libre. */
@ApplicationScoped
public class FavoriteParkingService {

    static final int MAX_FAVORITES = 10;

    /** Un favori à l'écran ; le nom manque tant que M2 ne fournit pas ParkingQueryService. */
    public record Favorite(long parkingId, String name) implements java.io.Serializable {
    }

    @Inject
    private FavoriteParkingRepository favorites;

    @Inject
    private UserContext userContext;

    @Inject
    private NotificationService sender;

    // Fourni par M2 (Idriss) : facultatif tant que M2 n'est pas livré, pour ne pas casser le déploiement
    @Inject
    private Instance<ParkingQueryService> parkings;

    public List<Favorite> list() {
        return favorites.parkingIds(requireDriver()).stream()
                .map(id -> new Favorite(id, parking(id).map(ParkingSummary::name).orElse("Parking n° " + id)))
                .toList();
    }

    @Transactional
    public void add(long parkingId) {
        long userId = requireDriver();
        if (!favorites.parkingIds(userId).contains(parkingId) && favorites.count(userId) >= MAX_FAVORITES) {
            throw new BusinessException(409, "TOO_MANY_FAVORITES", "Pas plus de " + MAX_FAVORITES + " parkings favoris");
        }
        if (!favorites.add(userId, parkingId, LocalDateTime.now(ZoneOffset.UTC))) {
            throw new BusinessException(404, "NOT_FOUND", "Parking introuvable");
        }
    }

    @Transactional
    public void remove(long parkingId) {
        if (!favorites.remove(requireDriver(), parkingId)) {
            throw new BusinessException(404, "NOT_FOUND", "Ce parking n'est pas dans vos favoris");
        }
    }

    /** Appelé chaque minute : retient les favoris complets, prévient quand une place s'y libère. */
    @Transactional
    public int checkAvailability() {
        if (!parkings.isResolvable()) {
            return 0;
        }
        int sent = 0;
        for (long parkingId : favorites.allParkingIds()) {
            Optional<ParkingSummary> parking = parking(parkingId);
            if (parking.isEmpty()) {
                continue;
            }
            if (parking.get().freeSpots() <= 0) {
                favorites.markFull(parkingId);
                continue;
            }
            for (long userId : favorites.releaseFull(parkingId)) {
                sender.notifyUser(userId, NotificationType.FAVORITE_AVAILABLE,
                        "Place libre : " + parking.get().name(),
                        "Votre parking favori " + parking.get().name() + " était complet : "
                                + parking.get().freeSpots() + " place(s) libre(s) maintenant.");
                sent++;
            }
        }
        return sent;
    }

    private Optional<ParkingSummary> parking(long parkingId) {
        return parkings.isResolvable() ? parkings.get().findById(parkingId) : Optional.empty();
    }

    private long requireDriver() {
        if (userContext.currentRole() != RoleName.DRIVER) {
            throw new BusinessException(403, "FORBIDDEN", "Réservé aux conducteurs");
        }
        return userContext.currentUserId();
    }
}
