package ma.emsi.smartpark.reservation.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.IdempotencyKeys;
import ma.emsi.smartpark.common.persistence.RetryOnDeadlock;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.PaymentService;
import ma.emsi.smartpark.contract.PricingService;
import ma.emsi.smartpark.contract.QrCodeService;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.contract.dto.QrCode;
import ma.emsi.smartpark.contract.dto.Quote;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.SpotLabel;
import ma.emsi.smartpark.reservation.repository.ReservationRepository;
import ma.emsi.smartpark.reservation.service.ScoringService.Candidate;
import ma.emsi.smartpark.reservation.service.ScoringService.Scored;

/**
 * Réservation intelligente : proposition par le score, réservation sans doublon, annulation, prolongation, expiration.
 * Les parkings (M2) et les devis (M6) viennent d'Idriss : tant qu'ils manquent, ces étapes répondent 503
 * et s'activent toutes seules à leur livraison.
 */
@ApplicationScoped
public class ReservationService {

    /** Les dates sont stockées en UTC ; les conducteurs saisissent et lisent l'heure du Maroc. */
    public static final ZoneId LOCAL_ZONE = ZoneId.of("Africa/Casablanca");
    static final String OPERATION = "RESERVATION_CREATE";
    static final int MAX_TRIES = 3;
    static final int ALTERNATIVES = 2;
    static final Duration MIN_DURATION = Duration.ofMinutes(15);
    static final Duration MAX_DURATION = Duration.ofHours(24);
    static final Duration MAX_ADVANCE = Duration.ofDays(30);
    static final Duration FREE_CANCEL_BEFORE = Duration.ofMinutes(15);
    static final Duration EXPIRE_AFTER = Duration.ofMinutes(15);
    static final int DEFAULT_RADIUS = 2000;
    static final int MAX_RADIUS = 20000;
    static final int LIST_SIZE = 100;
    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy 'à' HH:mm", Locale.FRANCE);

    /** Demande de réservation ; dates en UTC. parkingId : parking choisi, sinon recherche autour de la position. */
    public record ReservationRequest(long vehicleId, LocalDateTime start, LocalDateTime end,
                                     Double latitude, Double longitude, Long parkingId, String profile, Integer radiusMeters) {
    }

    /** Réservation créée (ou retrouvée par sa clé), et les places suivantes du classement. */
    public record Booking(Reservation reservation, SpotLabel spot, List<Scored> alternatives, boolean replayed) {
    }

    @Inject
    private ReservationRepository reservations;

    @Inject
    private ReservationLookups lookups;

    @Inject
    private IdempotencyKeys keys;

    @Inject
    private UserContext userContext;

    @Inject
    private NotificationService notifications;

    @Inject
    private Instance<ParkingQueryService> parkings;

    @Inject
    private Instance<PricingService> pricing;

    @Inject
    private QrCodeService qrCodes;

    @Inject
    private PaymentService payments;

    // ---------- recherche et proposition ----------

    /** Parkings proches (M2), filtrés par nom et disponibilité ; sans position, tous les parkings portant ce nom. */
    public List<ParkingSummary> searchParkings(Double latitude, Double longitude, Integer radiusMeters,
                                               SpotCategory category, boolean onlyAvailable, String name) {
        ParkingQueryService query = require(parkings, "La recherche des parkings (module M2)");
        if (latitude == null || longitude == null) {
            return lookups.activeParkings(name == null ? "" : name.strip()).stream()
                    .map(id -> query.findById(id).orElse(null))
                    .filter(java.util.Objects::nonNull)
                    .map(p -> category == null ? p : new ParkingSummary(p.id(), p.name(), p.address(), p.latitude(), p.longitude(),
                            freeSpots(query, p.id(), category)))
                    .filter(p -> p.freeSpots() > 0 || !onlyAvailable && category == null)
                    .toList();
        }
        String filter = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
        return query.findNearby(latitude, longitude, radius(radiusMeters), category).stream()
                .filter(p -> !onlyAvailable || p.freeSpots() > 0)
                .filter(p -> filter.isEmpty() || p.name().toLowerCase(Locale.ROOT).contains(filter))
                .toList();
    }

    private static int freeSpots(ParkingQueryService query, long parkingId, SpotCategory category) {
        return (int) query.findSpots(parkingId).stream()
                .filter(s -> s.active() && s.category() == category && s.status() == SpotStatus.LIBRE).count();
    }

    /** Places compatibles et libres sur le créneau, de la meilleure à la moins bonne. */
    @Transactional
    public List<Scored> propose(ReservationRequest request) {
        long userId = requireDriver();
        validate(request);
        SpotCategory category = lookups.vehicles(userId).stream().filter(v -> v.id() == request.vehicleId())
                .findFirst().orElseThrow(() -> BusinessException.notFound("Véhicule introuvable")).category();
        return rank(request, category);
    }

    private List<Scored> rank(ReservationRequest request, SpotCategory category) {
        ParkingQueryService parkingQuery = require(parkings, "La recherche des parkings (module M2)");
        PricingService pricingService = require(pricing, "Le calcul du prix (module M6)");

        List<ParkingSummary> chosen;
        if (request.parkingId() != null) {
            chosen = List.of(parkingQuery.findById(request.parkingId()).orElseThrow(() -> BusinessException.notFound("Parking introuvable")));
            requireOpen(request.parkingId(), request.start(), request.end());
        } else {
            if (request.latitude() == null || request.longitude() == null) {
                throw invalid("Indiquez votre position ou choisissez un parking");
            }
            // Toutes catégories : M2 écarterait sinon un parking sans place libre maintenant, alors qu'on réserve pour plus tard
            chosen = parkingQuery.findNearby(request.latitude(), request.longitude(), radius(request.radiusMeters()), null).stream()
                    .filter(p -> isOpen(p.id(), request.start()) && isOpen(p.id(), request.end()))
                    .toList();
        }

        List<Candidate> candidates = new ArrayList<>();
        for (ParkingSummary parking : chosen) {
            List<SpotSummary> spots = parkingQuery.findSpots(parking.id()).stream()
                    .filter(s -> s.status() != SpotStatus.INDISPONIBLE)
                    .filter(s -> ScoringService.categoryPenalty(category, s.category()) != null)
                    .toList();
            Set<Long> busy = reservations.busySpots(spots.stream().map(SpotSummary::id).toList(), request.start(), request.end());
            double distance = request.latitude() == null || request.longitude() == null ? 0
                    : ScoringService.haversineMeters(request.latitude(), request.longitude(), parking.latitude(), parking.longitude());
            Map<SpotCategory, Quote> quotes = new EnumMap<>(SpotCategory.class);
            for (SpotSummary spot : spots) {
                if (busy.contains(spot.id())) {
                    continue;
                }
                Quote quote = quotes.computeIfAbsent(spot.category(),
                        c -> pricingService.quote(parking.id(), c, request.start(), request.end(), userContext.currentUserId()));
                candidates.add(new Candidate(spot.id(), spot.number(), parking.id(), parking.name(), spot.category(), distance,
                        quote.hourlyRate(), spot.walkingMeters(), quote.pricingRuleId(), quote.total()));
            }
        }
        return ScoringService.rank(candidates, category, lookups.weights(request.profile()));
    }

    // ---------- réservation ----------

    /**
     * Réserve la meilleure place libre. Même clé = même réservation (double clic, rafraîchissement, nouvel envoi de l'API).
     * Sous verrou : la place (PESSIMISTIC_WRITE) puis contrôle de chevauchement ; place prise entre-temps : la suivante, 3 essais.
     */
    @RetryOnDeadlock
    @Transactional
    public Booking reserve(ReservationRequest request, String idempotencyKey) {
        long userId = requireDriver();
        String key = IdempotencyKeys.require(idempotencyKey);
        validate(request);
        LocalDateTime now = now();
        if (!keys.claim(userId, OPERATION, key, now)) {
            Reservation existing = keys.resource(userId, OPERATION, key).flatMap(reservations::findByIdForUpdate)
                    .orElseThrow(() -> BusinessException.conflict("DUPLICATE_REQUEST", "Cette demande a déjà été traitée"));
            return new Booking(existing, lookups.spotLabels(List.of(existing.getSpotId())).get(existing.getSpotId()), List.of(), true);
        }

        SpotCategory category = lookups.lockVehicle(request.vehicleId(), userId)
                .orElseThrow(() -> BusinessException.notFound("Véhicule introuvable"));
        if (reservations.countVehicleOverlapping(request.vehicleId(), request.start(), request.end(), 0) > 0) {
            throw BusinessException.conflict("VEHICLE_BUSY", "Ce véhicule a déjà une réservation sur ce créneau");
        }
        List<Scored> ranked = rank(request, category);
        if (ranked.isEmpty()) {
            throw BusinessException.conflict("NO_SPOT", "Aucune place disponible pour ce créneau");
        }
        for (int i = 0; i < Math.min(MAX_TRIES, ranked.size()); i++) {
            Candidate c = ranked.get(i).candidate();
            if (!lookups.lockUsableSpot(c.spotId())
                    || reservations.countOverlapping(c.spotId(), request.start(), request.end(), 0) > 0) {
                continue;
            }
            Reservation reservation = new Reservation(userId, request.vehicleId(), c.spotId(), c.pricingRuleId(),
                    request.start(), request.end(), c.total());
            reservations.add(reservation);
            reservations.addHistory(new ReservationHistory(reservation.getId(), ReservationStatus.CONFIRMEE, userId, null));
            keys.setResource(userId, OPERATION, key, reservation.getId());
            // Envoyée seulement si la transaction est validée (M9)
            notifications.notifyUser(userId, NotificationType.RESERVATION_CONFIRMED, "Réservation confirmée",
                    "Place " + c.spotNumber() + " au " + c.parkingName() + ", le " + local(request.start())
                            + " (heure du Maroc). Prix garanti : " + price(c.total()) + " DH.");
            List<Scored> alternatives = ranked.stream().skip(i + 1L).limit(ALTERNATIVES).toList();
            SpotLabel label = new SpotLabel(c.spotId(), c.spotNumber(), c.parkingId(), c.parkingName(), c.category());
            return new Booking(reservation, label, alternatives, false);
        }
        throw BusinessException.conflict("SPOT_TAKEN", "Place plus disponible : elle vient d'être réservée, réessayez");
    }

    // ---------- consultation ----------

    /** Réservations visibles : les siennes (conducteur), celles de ses parkings (gestionnaire), toutes (administrateur). */
    public List<Reservation> list() {
        RoleName role = userContext.currentRole();
        return switch (role) {
            case DRIVER -> reservations.findByUser(userContext.currentUserId(), LIST_SIZE);
            case ADMIN -> reservations.findLatest(LIST_SIZE);
            case MANAGER -> reservations.findBySpots(lookups.spotsOfParkings(userContext.assignedParkingIds()), LIST_SIZE);
            default -> throw new BusinessException(403, "FORBIDDEN", "Accès refusé");
        };
    }

    /** Réservations que l'administrateur ou le gestionnaire (ses parkings) peut annuler, la plus proche d'abord. */
    public List<Reservation> confirmed() {
        return switch (userContext.currentRole()) {
            case ADMIN -> reservations.findConfirmed(null);
            case MANAGER -> reservations.findConfirmed(lookups.spotsOfParkings(userContext.assignedParkingIds()));
            default -> throw new BusinessException(403, "FORBIDDEN", "Accès refusé");
        };
    }

    /** Le prix de cette réservation est déjà payé : après une annulation, le remboursement se fait dans « Paiements » (M8). */
    public boolean paid(long reservationId) {
        return !lookups.settled(List.of(reservationId)).isEmpty();
    }

    public Reservation get(long reservationId) {
        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (!canSee(reservation)) {
            throw BusinessException.notFound("Réservation introuvable");
        }
        return reservation;
    }

    public List<ReservationHistory> history(List<Long> reservationIds) {
        return reservations.history(reservationIds);
    }

    public Map<Long, SpotLabel> spotLabels(List<Reservation> list) {
        return lookups.spotLabels(list.stream().map(Reservation::getSpotId).collect(Collectors.toSet()));
    }

    public Map<Long, String> plates(List<Reservation> list) {
        return lookups.plates(list.stream().map(Reservation::getVehicleId).collect(Collectors.toSet()));
    }

    public List<ReservationLookups.VehicleOption> myVehicles() {
        return lookups.vehicles(requireDriver());
    }

    public List<String> profiles() {
        return lookups.profiles();
    }

    /** QR Code à présenter (M7) : pour le conducteur de la réservation seulement. */
    public Optional<QrCode> qr(Reservation reservation) {
        return userContext.currentRole() == RoleName.DRIVER && reservation.getUserId() == userContext.currentUserId()
                ? qrCodes.current(reservation.getId()) : Optional.empty();
    }

    /** Le conducteur peut encore annuler gratuitement. */
    public boolean cancellable(Reservation reservation) {
        return reservation.getStatus() == ReservationStatus.CONFIRMEE
                && now().isBefore(reservation.getStartTime().minus(FREE_CANCEL_BEFORE));
    }

    /** Plus après la fin du créneau : la pénalité de retard s'applique. */
    public boolean extendable(Reservation reservation) {
        return (reservation.getStatus() == ReservationStatus.CONFIRMEE || reservation.getStatus() == ReservationStatus.EN_COURS)
                && now().isBefore(reservation.getEndTime());
    }

    // ---------- annulation, prolongation, expiration ----------

    /**
     * Conducteur : la sienne, jusqu'à 15 min avant le début. Administrateur et gestionnaire (ses parkings) : à tout moment.
     * Renvoie le montant remboursé au conducteur : automatique s'il annule lui-même, sinon le gestionnaire s'en charge (M8).
     */
    @Transactional
    public BigDecimal cancel(long reservationId, String reason) {
        Reservation reservation = reservations.findByIdForUpdate(reservationId)
                .filter(this::canSee)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (reservation.getStatus() != ReservationStatus.CONFIRMEE) {
            throw BusinessException.conflict("NOT_CANCELLABLE", "Seule une réservation confirmée peut être annulée");
        }
        RoleName role = userContext.currentRole();
        if (role == RoleName.DRIVER && !cancellable(reservation)) {
            throw BusinessException.conflict("CANCEL_TOO_LATE", "Annulation impossible moins de 15 min avant le début");
        }
        if (role == RoleName.AGENT) {
            throw new BusinessException(403, "FORBIDDEN", "Accès refusé");
        }
        String text = reason == null || reason.isBlank() ? null : reason.strip();
        if (text != null && text.length() > 255) {
            throw invalid("Motif trop long (255 caractères au plus)");
        }
        reservation.changeStatus(ReservationStatus.ANNULEE);
        reservations.addHistory(new ReservationHistory(reservation.getId(), ReservationStatus.ANNULEE, userContext.currentUserId(), text));
        if (role == RoleName.DRIVER) {
            return payments.refundCancelled(reservation.getId());
        } else {
            notifications.notifyUser(reservation.getUserId(), NotificationType.RESERVATION_CONFIRMED, "Réservation annulée par le parking",
                    "Votre réservation du " + local(reservation.getStartTime()) + " est annulée."
                            + (text == null ? "" : " Motif : " + text + "."));
            return BigDecimal.ZERO;
        }
    }

    /**
     * [S] Prolonger sa réservation avant sa fin, si la place et le véhicule restent libres ; le nouveau prix vient du devis (M6).
     * Prix déjà payé : la différence se règle à la sortie (M7).
     */
    @RetryOnDeadlock
    @Transactional
    public Reservation extend(long reservationId, LocalDateTime newEnd) {
        long userId = requireDriver();
        // Véhicule verrouillé en premier, comme dans reserve() : sinon les deux peuvent se bloquer mutuellement
        reservations.findById(reservationId).filter(r -> r.getUserId() == userId)
                .ifPresent(r -> lookups.lockVehicle(r.getVehicleId(), userId));
        Reservation reservation = reservations.findByIdForUpdate(reservationId)
                .filter(r -> r.getUserId() == userId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (!extendable(reservation)) {
            throw BusinessException.conflict("NOT_EXTENDABLE", "Seule une réservation confirmée ou en cours, avant sa fin, peut être prolongée");
        }
        if (newEnd == null || !newEnd.isAfter(reservation.getEndTime())) {
            throw invalid("La nouvelle fin doit être après la fin actuelle");
        }
        if (Duration.between(reservation.getStartTime(), newEnd).compareTo(MAX_DURATION) > 0) {
            throw invalid("Une réservation dure 24 h au plus");
        }
        if (reservations.countVehicleOverlapping(reservation.getVehicleId(), reservation.getStartTime(), newEnd, reservation.getId()) > 0) {
            throw BusinessException.conflict("VEHICLE_BUSY", "Ce véhicule a déjà une autre réservation avant cette heure");
        }
        PricingService pricingService = require(pricing, "Le calcul du prix (module M6)");
        if (!lookups.lockUsableSpot(reservation.getSpotId())
                || reservations.countOverlapping(reservation.getSpotId(), reservation.getStartTime(), newEnd, reservation.getId()) > 0) {
            throw BusinessException.conflict("SPOT_TAKEN", "La place n'est pas libre jusqu'à cette heure");
        }
        SpotLabel spot = lookups.spotLabels(List.of(reservation.getSpotId())).get(reservation.getSpotId());
        requireOpen(spot.parkingId(), newEnd, newEnd);
        Quote quote = pricingService.quote(spot.parkingId(), spot.category(), reservation.getStartTime(), newEnd, userId);
        reservation.extendTo(newEnd, quote.pricingRuleId(), quote.total());
        reservations.addHistory(new ReservationHistory(reservation.getId(), reservation.getStatus(), userId,
                "Prolongée jusqu'au " + local(newEnd)));
        return reservation;
    }

    /** Appelé chaque minute : une réservation confirmée sans entrée 15 min après son début expire. */
    @Transactional
    public int expireOverdue() {
        List<Reservation> overdue = reservations.findToExpire(now().minus(EXPIRE_AFTER));
        for (Reservation reservation : overdue) {
            reservation.changeStatus(ReservationStatus.EXPIREE);
            reservations.addHistory(new ReservationHistory(reservation.getId(), ReservationStatus.EXPIREE, null,
                    "Aucune entrée 15 min après le début"));
            BigDecimal penalty = noShowPenalties(List.of(reservation)).get(reservation.getId());
            notifications.notifyUser(reservation.getUserId(), NotificationType.RESERVATION_REMINDER, "Réservation expirée",
                    "Vous n'êtes pas venu pour le créneau du " + local(reservation.getStartTime()) + "."
                            + (penalty == null ? "" : " Pénalité d'absence : " + price(penalty) + " DH, à payer dans « Mes réservations »."));
        }
        return overdue.size();
    }

    /** Pénalités d'absence restant à payer, par réservation ; rien si le prix du créneau a déjà été payé. */
    public Map<Long, BigDecimal> noShowPenalties(List<Reservation> list) {
        List<Reservation> expired = list.stream().filter(r -> r.getStatus() == ReservationStatus.EXPIREE).toList();
        if (expired.isEmpty() || !pricing.isResolvable()) {
            return Map.of();
        }
        Set<Long> settled = lookups.settled(expired.stream().map(Reservation::getId).toList());
        Map<Long, BigDecimal> due = new HashMap<>();
        for (Reservation r : expired) {
            BigDecimal penalty = settled.contains(r.getId()) ? BigDecimal.ZERO : pricing.get().noShowPenalty(r.getPricingRuleId());
            if (penalty.signum() > 0) {
                due.put(r.getId(), penalty);
            }
        }
        return due;
    }

    /** Le conducteur paie sa pénalité d'absence (M8 limite à 3 essais et interdit le double paiement). */
    @Transactional
    public PaymentResult payNoShow(long reservationId, String cardNumber) {
        long userId = requireDriver();
        Reservation reservation = reservations.findById(reservationId)
                .filter(r -> r.getUserId() == userId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        BigDecimal penalty = noShowPenalties(List.of(reservation)).get(reservationId);
        if (penalty == null) {
            throw BusinessException.conflict("NO_PENALTY", "Aucune pénalité à payer pour cette réservation");
        }
        return payments.chargeNoShow(reservationId, penalty, cardNumber);
    }

    // ---------- règles communes ----------

    void validate(ReservationRequest request) {
        if (request == null || request.start() == null || request.end() == null) {
            throw invalid("Créneau obligatoire");
        }
        LocalDateTime now = now();
        if (request.start().isBefore(now.minusMinutes(1))) {
            throw invalid("Le début du créneau est déjà passé");
        }
        Duration length = Duration.between(request.start(), request.end());
        if (length.compareTo(MIN_DURATION) < 0) {
            throw invalid("Un créneau dure au moins 15 min");
        }
        if (length.compareTo(MAX_DURATION) > 0) {
            throw invalid("Un créneau dure 24 h au plus");
        }
        if (request.start().isAfter(now.plus(MAX_ADVANCE))) {
            throw invalid("On réserve 30 jours à l'avance au plus");
        }
    }

    /** L'arrivée et la sortie doivent tomber pendant les heures d'ouverture ; la voiture peut rester la nuit. */
    private void requireOpen(long parkingId, LocalDateTime... times) {
        for (LocalDateTime time : times) {
            if (!isOpen(parkingId, time)) {
                ZonedDateTime local = time.atZone(ZoneOffset.UTC).withZoneSameInstant(LOCAL_ZONE);
                String day = dayKey(local);
                List<String> slot = lookups.openingHours(parkingId).get(day);
                throw BusinessException.conflict("PARKING_CLOSED", "Parking fermé le " + local.format(DISPLAY) + ". Ouverture ce jour-là : "
                        + (slot == null ? "aucune" : slot.get(0) + " - " + slot.get(1)));
            }
        }
    }

    /** Parking sans horaires : toujours ouvert. Jour absent : fermé. */
    private boolean isOpen(long parkingId, LocalDateTime utc) {
        Map<String, List<String>> hours = lookups.openingHours(parkingId);
        if (hours.isEmpty()) {
            return true;
        }
        ZonedDateTime local = utc.atZone(ZoneOffset.UTC).withZoneSameInstant(LOCAL_ZONE);
        List<String> slot = hours.get(dayKey(local));
        LocalTime time = local.toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        return slot != null && !time.isBefore(LocalTime.parse(slot.get(0))) && !time.isAfter(LocalTime.parse(slot.get(1)));
    }

    private static String dayKey(ZonedDateTime local) {
        return local.getDayOfWeek().name().substring(0, 3);
    }

    private boolean canSee(Reservation reservation) {
        return switch (userContext.currentRole()) {
            case DRIVER -> reservation.getUserId() == userContext.currentUserId();
            case ADMIN -> true;
            case MANAGER -> Optional.ofNullable(lookups.spotLabels(List.of(reservation.getSpotId())).get(reservation.getSpotId()))
                    .map(s -> userContext.assignedParkingIds().contains(s.parkingId())).orElse(false);
            default -> false;
        };
    }

    private long requireDriver() {
        if (userContext.currentRole() != RoleName.DRIVER) {
            throw new BusinessException(403, "FORBIDDEN", "Réservé aux conducteurs");
        }
        return userContext.currentUserId();
    }

    private static <T> T require(Instance<T> dependency, String what) {
        if (!dependency.isResolvable()) {
            throw new BusinessException(503, "NOT_YET_AVAILABLE", what + " n'est pas encore livré : réservation automatique bientôt disponible");
        }
        return dependency.get();
    }

    private static int radius(Integer radiusMeters) {
        int radius = radiusMeters == null ? DEFAULT_RADIUS : radiusMeters;
        if (radius < 100 || radius > MAX_RADIUS) {
            throw invalid("Rayon entre 100 m et 20 km");
        }
        return radius;
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(400, "VALIDATION", message);
    }

    static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    /** Heure du Maroc, pour les messages. */
    public static String local(LocalDateTime utc) {
        return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(LOCAL_ZONE).format(DISPLAY);
    }

    public static BigDecimal price(BigDecimal amount) {
        return amount.setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
