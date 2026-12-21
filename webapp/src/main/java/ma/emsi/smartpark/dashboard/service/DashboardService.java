package ma.emsi.smartpark.dashboard.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.dashboard.model.DashboardStats;
import ma.emsi.smartpark.dashboard.model.DashboardStats.HourAmount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.StatusCount;
import ma.emsi.smartpark.dashboard.model.DashboardStats.Stay;
import ma.emsi.smartpark.dashboard.model.Overview;
import ma.emsi.smartpark.dashboard.model.Overview.Incidents;
import ma.emsi.smartpark.dashboard.model.Overview.Occupancy;
import ma.emsi.smartpark.dashboard.model.Overview.ParkingRow;
import ma.emsi.smartpark.dashboard.model.PeakHour;
import ma.emsi.smartpark.dashboard.model.Revenue;
import ma.emsi.smartpark.dashboard.model.Revenue.Point;
import ma.emsi.smartpark.dashboard.repository.DashboardRepository;

/**
 * Tableau de bord : administrateur (tous les parkings) et gestionnaire (les siens).
 * parkingId null = tous les parkings visibles.
 */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class DashboardService {

    static final Duration CACHE = Duration.ofSeconds(60);
    static final int DAYS = 30;
    static final int MONTHS = 12;
    private static final ZoneId MOROCCO = ZoneId.of("Africa/Casablanca");

    private record Cached(DashboardStats stats, Instant loadedAt) {
    }

    @Inject
    private DashboardRepository repository;

    @Inject
    private ParkingStructureService structure;

    @Inject
    private AccessGuard guard;

    /** Remplacée dans les tests. */
    Supplier<Instant> clock = Instant::now;

    // Une seule copie pour tout le monde, filtrée ensuite selon les droits.
    // shortcut: cache par serveur ; passer à un cache partagé si l'application tourne sur plusieurs serveurs
    private Cached cached;

    public Overview overview(Long parkingId) {
        List<ParkingSummary> parkings = visible(parkingId);
        DashboardStats stats = stats();
        List<ParkingRow> rows = parkings.stream().map(p -> row(p, stats)).toList();
        Set<Long> ids = ids(parkings);
        boolean global = parkingId == null && guard.isAdmin();
        return new Overview(total(rows), revenueToday(stats, ids), revenueMonth(stats, r -> r.parkingId() != null && ids.contains(r.parkingId())),
                global ? revenueMonth(stats, r -> r.parkingId() == null) : null,
                reservations(stats, ids), averageMinutes(stats, ids),
                new Incidents(count(stats.incidents(), ids, "OPEN"), count(stats.incidents(), ids, "IN_PROGRESS"),
                        count(stats.incidents(), ids, "CLOSED")),
                rows);
    }

    public Revenue revenue(Long parkingId) {
        Set<Long> ids = ids(visible(parkingId));
        Map<LocalDate, BigDecimal> byDay = new HashMap<>();
        Map<YearMonth, BigDecimal> byMonth = new HashMap<>();
        for (HourAmount r : stats().revenue()) {
            if (r.parkingId() != null && ids.contains(r.parkingId())) {
                LocalDate day = local(r.hour()).toLocalDate();
                byDay.merge(day, r.amount(), BigDecimal::add);
                byMonth.merge(YearMonth.from(day), r.amount(), BigDecimal::add);
            }
        }
        LocalDate today = today();
        YearMonth month = YearMonth.from(today);
        return new Revenue(
                IntStream.range(0, DAYS).mapToObj(i -> today.minusDays(DAYS - 1L - i))
                        .map(d -> new Point(d, money(byDay.get(d)))).toList(),
                IntStream.range(0, MONTHS).mapToObj(i -> month.minusMonths(MONTHS - 1L - i))
                        .map(m -> new Point(m.atDay(1), money(byMonth.get(m)))).toList());
    }

    /** Les 24 heures, même sans entrée. */
    public List<PeakHour> peakHours(Long parkingId) {
        Set<Long> ids = ids(visible(parkingId));
        long[] hours = new long[24];
        stats().entries().stream().filter(e -> ids.contains(e.parkingId()))
                .forEach(e -> hours[local(e.hour()).getHour()] += e.count());
        return IntStream.range(0, 24).mapToObj(h -> new PeakHour(h, hours[h])).toList();
    }

    /** Mêmes chiffres que la page, pour Excel en français : UTF-8 avec BOM, points-virgules, virgule décimale. */
    public String csv(Long parkingId) {
        Overview o = overview(parkingId);
        Revenue revenue = revenue(parkingId);
        StringBuilder csv = new StringBuilder("\uFEFF");
        line(csv, "Parking", "Capacité", "Libres", "Réservées", "Occupées", "Indisponibles", "Occupation (%)",
                "Revenus du mois (DH)", "Réservations (30 jours)", "Durée moyenne (min)", "Incidents à traiter");
        for (ParkingRow p : o.parkings()) {
            Occupancy c = p.occupancy();
            line(csv, p.name(), c.capacity(), c.free(), c.reserved(), c.occupied(), c.unavailable(), c.ratePercent(),
                    p.revenueMonth(), p.reservations(), p.averageStayMinutes(), p.openIncidents());
        }
        line(csv);
        line(csv, "Jour", "Revenus (DH)");
        revenue.daily().forEach(p -> line(csv, p.date(), p.amount()));
        line(csv);
        line(csv, "Mois", "Revenus (DH)");
        revenue.monthly().forEach(p -> line(csv, YearMonth.from(p.date()), p.amount()));
        line(csv);
        line(csv, "Statut des réservations", "Nombre");
        o.reservations().forEach((status, count) -> line(csv, status, count));
        line(csv);
        line(csv, "Heure", "Entrées");
        peakHours(parkingId).forEach(h -> line(csv, h.hour() + " h", h.entries()));
        return csv.toString();
    }

    private static void line(StringBuilder csv, Object... cells) {
        csv.append(Stream.of(cells).map(DashboardService::cell).collect(Collectors.joining(";"))).append("\r\n");
    }

    private static String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal number) {
            return number.toPlainString().replace('.', ',');
        }
        String text = value.toString();
        // Un nom de parking commençant par = + - @ serait exécuté comme une formule par Excel
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return text.matches("(?s).*[;\"\r\n].*") ? '"' + text.replace("\"", "\"\"") + '"' : text;
    }

    /** Parkings que l'utilisateur peut voir. Autre rôle ou parking d'un autre : 403. */
    private List<ParkingSummary> visible(Long parkingId) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (parkingId == null) {
            return structure.allParkings().stream().filter(p -> guard.canAccessParking(p.id())).toList();
        }
        guard.requireParkingAccess(parkingId);
        List<ParkingSummary> found = structure.allParkings().stream().filter(p -> p.id() == parkingId).toList();
        if (found.isEmpty()) {
            throw BusinessException.notFound("Parking introuvable");
        }
        return found;
    }

    /** synchronized : à l'expiration, une seule demande recalcule et les autres attendent son résultat. */
    private synchronized DashboardStats stats() {
        Instant now = clock.get();
        if (cached == null || !now.isBefore(cached.loadedAt().plus(CACHE))) {
            LocalDateTime revenueFrom = YearMonth.from(today()).minusMonths(MONTHS - 1L).atDay(1).atStartOfDay(MOROCCO)
                    .withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
            cached = new Cached(repository.load(revenueFrom, LocalDateTime.ofInstant(now, ZoneOffset.UTC).minusDays(DAYS)), now);
        }
        return cached.stats();
    }

    private ParkingRow row(ParkingSummary p, DashboardStats stats) {
        Set<Long> id = Set.of(p.id());
        return new ParkingRow(p.id(), p.name(),
                structure.occupancy(p.id()).map(DashboardService::occupancy).orElse(new Occupancy(0, 0, 0, 0, 0, percent(0, 0))),
                revenueMonth(stats, r -> r.parkingId() != null && r.parkingId() == p.id()),
                reservations(stats, id).values().stream().mapToLong(Long::longValue).sum(),
                averageMinutes(stats, id),
                count(stats.incidents(), id, "OPEN") + count(stats.incidents(), id, "IN_PROGRESS"));
    }

    private static Occupancy occupancy(OccupancySnapshot o) {
        return new Occupancy(o.capacity(), o.free(), o.reserved(), o.occupied(), o.unavailable(),
                percent(o.occupied() + o.reserved(), o.capacity()));
    }

    private static Occupancy total(List<ParkingRow> rows) {
        Function<Function<Occupancy, Integer>, Integer> sum = f -> rows.stream().mapToInt(r -> f.apply(r.occupancy())).sum();
        int capacity = sum.apply(Occupancy::capacity);
        int reserved = sum.apply(Occupancy::reserved);
        int occupied = sum.apply(Occupancy::occupied);
        return new Occupancy(capacity, sum.apply(Occupancy::free), reserved, occupied, sum.apply(Occupancy::unavailable),
                percent(occupied + reserved, capacity));
    }

    private static BigDecimal percent(int part, int whole) {
        return whole == 0 ? BigDecimal.ZERO.setScale(1)
                : BigDecimal.valueOf(part * 100L).divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP);
    }

    private BigDecimal revenueToday(DashboardStats stats, Set<Long> ids) {
        LocalDate today = today();
        return sum(stats.revenue().stream().filter(r -> r.parkingId() != null && ids.contains(r.parkingId()))
                .filter(r -> local(r.hour()).toLocalDate().equals(today)));
    }

    private BigDecimal revenueMonth(DashboardStats stats, Predicate<HourAmount> filter) {
        YearMonth month = YearMonth.from(today());
        return sum(stats.revenue().stream().filter(filter).filter(r -> YearMonth.from(local(r.hour())).equals(month)));
    }

    private static BigDecimal sum(Stream<HourAmount> amounts) {
        return money(amounts.map(HourAmount::amount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static BigDecimal money(BigDecimal amount) {
        return (amount == null ? BigDecimal.ZERO : amount).setScale(2, RoundingMode.HALF_UP);
    }

    private static Map<ReservationStatus, Long> reservations(DashboardStats stats, Set<Long> ids) {
        Map<ReservationStatus, Long> counts = new EnumMap<>(ReservationStatus.class);
        for (ReservationStatus status : ReservationStatus.values()) {
            counts.put(status, count(stats.reservations(), ids, status.name()));
        }
        return counts;
    }

    /** Moyenne pondérée par le nombre de stationnements de chaque parking. */
    private static Long averageMinutes(DashboardStats stats, Set<Long> ids) {
        List<Stay> stays = stats.stays().stream().filter(s -> ids.contains(s.parkingId())).toList();
        long count = stays.stream().mapToLong(Stay::count).sum();
        return count == 0 ? null : Math.round(stays.stream().mapToLong(Stay::seconds).sum() / 60.0 / count);
    }

    private static long count(Collection<StatusCount> rows, Set<Long> ids, String status) {
        return rows.stream().filter(r -> ids.contains(r.parkingId()) && r.status().equals(status)).mapToLong(StatusCount::count).sum();
    }

    private static Set<Long> ids(List<ParkingSummary> parkings) {
        return parkings.stream().map(ParkingSummary::id).collect(Collectors.toSet());
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.get(), MOROCCO);
    }

    private static LocalDateTime local(LocalDateTime utc) {
        return utc.atZone(ZoneOffset.UTC).withZoneSameInstant(MOROCCO).toLocalDateTime();
    }
}
