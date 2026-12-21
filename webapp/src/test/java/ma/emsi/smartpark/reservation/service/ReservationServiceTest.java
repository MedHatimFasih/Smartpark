package ma.emsi.smartpark.reservation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.enterprise.inject.Instance;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.IdempotencyKeys;
import ma.emsi.smartpark.contract.NotificationService;
import ma.emsi.smartpark.contract.ParkingQueryService;
import ma.emsi.smartpark.contract.PricingService;
import ma.emsi.smartpark.contract.UserContext;
import ma.emsi.smartpark.contract.dto.ParkingSummary;
import ma.emsi.smartpark.contract.dto.Quote;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.Weights;
import ma.emsi.smartpark.reservation.repository.ReservationRepository;
import ma.emsi.smartpark.reservation.service.ReservationService.Booking;
import ma.emsi.smartpark.reservation.service.ReservationService.ReservationRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {

    @Mock private ReservationRepository repository;
    @Mock private ReservationLookups lookups;
    @Mock private IdempotencyKeys keys;
    @Mock private UserContext userContext;
    @Mock private NotificationService notifications;
    @Mock private ma.emsi.smartpark.contract.PaymentService payments;
    @Mock private Instance<ParkingQueryService> parkings;
    @Mock private Instance<PricingService> pricing;
    @Mock private ParkingQueryService parkingQuery;
    @Mock private PricingService pricingService;

    @InjectMocks
    private ReservationService service;

    private final LocalDateTime start = LocalDateTime.now(ZoneOffset.UTC).plusHours(2).withNano(0);
    private final LocalDateTime end = start.plusHours(2);
    private final java.util.concurrent.atomic.AtomicLong ids = new java.util.concurrent.atomic.AtomicLong(100);

    @BeforeEach
    void prepare() throws Exception {
        set("parkings", parkings);
        set("pricing", pricing);
        lenient().when(userContext.currentRole()).thenReturn(RoleName.DRIVER);
        lenient().when(userContext.currentUserId()).thenReturn(3L);
        lenient().when(parkings.isResolvable()).thenReturn(true);
        lenient().when(parkings.get()).thenReturn(parkingQuery);
        lenient().when(pricing.isResolvable()).thenReturn(true);
        lenient().when(pricing.get()).thenReturn(pricingService);
        lenient().when(lookups.weights(any())).thenReturn(new Weights("Équilibré", 0.35, 0.30, 0.15, 0.20));
        lenient().when(parkingQuery.findById(1)).thenReturn(Optional.of(new ParkingSummary(1, "Gare", "Av.", 31.6, -8.0, 10)));
        lenient().when(parkingQuery.findSpots(1)).thenReturn(List.of(
                new SpotSummary(10, 1, 1, "A-10", SpotCategory.STANDARD, SpotStatus.LIBRE, 10, true),
                new SpotSummary(11, 1, 1, "A-11", SpotCategory.STANDARD, SpotStatus.LIBRE, 40, true),
                new SpotSummary(12, 1, 1, "A-12", SpotCategory.STANDARD, SpotStatus.LIBRE, 70, true),
                new SpotSummary(13, 1, 1, "A-13", SpotCategory.STANDARD, SpotStatus.INDISPONIBLE, 90, true),
                new SpotSummary(1, 1, 1, "A-01", SpotCategory.PMR, SpotStatus.LIBRE, 0, true)));
        lenient().when(pricingService.quote(anyLong(), any(), any(), any(), anyLong()))
                .thenReturn(new Quote(5, new BigDecimal("8.00"), new BigDecimal("16.00")));
        lenient().when(keys.claim(anyLong(), anyString(), anyString(), any())).thenReturn(true);
        lenient().when(lookups.lockVehicle(1, 3)).thenReturn(Optional.of(SpotCategory.STANDARD));
        lenient().when(lookups.lockUsableSpot(anyLong())).thenReturn(true);
        lenient().when(repository.busySpots(any(), any(), any())).thenReturn(Set.of());
        // Comme MySQL : l'enregistrement attribue un identifiant
        lenient().doAnswer(i -> withId(i.getArgument(0), ids.incrementAndGet())).when(repository).add(any());
    }

    private void set(String field, Object value) throws Exception {
        Field f = ReservationService.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(service, value);
    }

    private ReservationRequest request() {
        return new ReservationRequest(1, start, end, null, null, 1L, null, null);
    }

    private static Reservation withId(Reservation r, long id) {
        try {
            Field f = r.getClass().getSuperclass().getDeclaredField("id");
            f.setAccessible(true);
            f.set(r, id);
            return r;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void booksTheBestSpotWithGuaranteedPriceHistoryAndNotification() {
        Booking booking = service.reserve(request(), "key-1");

        Reservation r = booking.reservation();
        assertEquals(10L, r.getSpotId());          // la marche la plus courte, PMR et INDISPONIBLE exclues
        assertEquals(ReservationStatus.CONFIRMEE, r.getStatus());
        assertEquals(new BigDecimal("16.00"), r.getGuaranteedPrice());
        assertEquals(5L, r.getPricingRuleId());
        assertEquals(List.of(11L, 12L), booking.alternatives().stream().map(s -> s.candidate().spotId()).toList());
        verify(repository).addHistory(any(ReservationHistory.class));
        verify(notifications).notifyUser(eq(3L), eq(NotificationType.RESERVATION_CONFIRMED), anyString(), anyString());
    }

    @Test
    void takenSpotFallsBackToTheNextOne() {
        when(repository.countOverlapping(eq(10L), any(), any(), anyLong())).thenReturn(1L);
        assertEquals(11L, service.reserve(request(), "key-2").reservation().getSpotId());
    }

    @Test
    void threeTakenSpotsGive409() {
        when(repository.countOverlapping(anyLong(), any(), any(), anyLong())).thenReturn(1L);
        BusinessException e = assertThrows(BusinessException.class, () -> service.reserve(request(), "key-3"));
        assertEquals(409, e.getHttpStatus());
        assertEquals("SPOT_TAKEN", e.getCode());
        verify(repository, never()).add(any());
    }

    @Test
    void sameKeyReturnsTheSameReservationWithoutBookingAgain() {
        Reservation existing = withId(new Reservation(3, 1, 10, 5, start, end, BigDecimal.TEN), 42);
        when(keys.claim(anyLong(), anyString(), eq("again"), any())).thenReturn(false);
        when(keys.resource(3, ReservationService.OPERATION, "again")).thenReturn(Optional.of(42L));
        when(repository.findByIdForUpdate(42)).thenReturn(Optional.of(existing));

        Booking booking = service.reserve(request(), "again");

        assertSame(existing, booking.reservation());
        assertTrue(booking.replayed());
        verify(repository, never()).add(any());
        verify(notifications, never()).notifyUser(anyLong(), any(), anyString(), anyString());
    }

    @Test
    void vehicleAlreadyBookedOnTheSlotGives409() {
        when(repository.countVehicleOverlapping(eq(1L), any(), any(), anyLong())).thenReturn(1L);
        assertEquals("VEHICLE_BUSY", assertThrows(BusinessException.class, () -> service.reserve(request(), "k")).getCode());
    }

    @Test
    void rejectsInvalidSlotsAndMissingKey() {
        assertEquals(400, assertThrows(BusinessException.class, () -> service.reserve(request(), " ")).getHttpStatus());
        ReservationRequest past = new ReservationRequest(1, start.minusHours(5), start.minusHours(4), null, null, 1L, null, null);
        ReservationRequest tooShort = new ReservationRequest(1, start, start.plusMinutes(10), null, null, 1L, null, null);
        ReservationRequest tooLong = new ReservationRequest(1, start, start.plusHours(25), null, null, 1L, null, null);
        ReservationRequest tooFar = new ReservationRequest(1, start.plusDays(31), start.plusDays(31).plusHours(1), null, null, 1L, null, null);
        for (ReservationRequest bad : List.of(past, tooShort, tooLong, tooFar)) {
            assertEquals(400, assertThrows(BusinessException.class, () -> service.reserve(bad, "k")).getHttpStatus());
        }
    }

    @Test
    void withoutParkingOrPricingModulesAnswers503() {
        when(pricing.isResolvable()).thenReturn(false);
        BusinessException e = assertThrows(BusinessException.class, () -> service.reserve(request(), "k"));
        assertEquals(503, e.getHttpStatus());
        verify(repository, never()).add(any());
    }

    @Test
    void onlyDriversBook() {
        when(userContext.currentRole()).thenReturn(RoleName.MANAGER);
        assertEquals(403, assertThrows(BusinessException.class, () -> service.reserve(request(), "k")).getHttpStatus());
    }

    @Test
    void driverCancelsUntilFifteenMinutesBefore() {
        Reservation soon = withId(new Reservation(3, 1, 10, 5, LocalDateTime.now(ZoneOffset.UTC).plusMinutes(10), end, BigDecimal.TEN), 7);
        when(repository.findByIdForUpdate(7)).thenReturn(Optional.of(soon));
        assertEquals("CANCEL_TOO_LATE", assertThrows(BusinessException.class, () -> service.cancel(7, null)).getCode());

        Reservation later = withId(new Reservation(3, 1, 10, 5, start, end, BigDecimal.TEN), 8);
        when(repository.findByIdForUpdate(8)).thenReturn(Optional.of(later));
        when(payments.refundCancelled(8)).thenReturn(BigDecimal.TEN);
        assertEquals(BigDecimal.TEN, service.cancel(8, null));
        assertEquals(ReservationStatus.ANNULEE, later.getStatus());
        ArgumentCaptor<ReservationHistory> history = ArgumentCaptor.forClass(ReservationHistory.class);
        verify(repository).addHistory(history.capture());
        assertEquals(3L, history.getValue().getAuthorId());
    }

    @Test
    void driverCannotSeeOrCancelSomeoneElsesReservation() {
        Reservation other = withId(new Reservation(4, 3, 10, 5, start, end, BigDecimal.TEN), 9);
        when(repository.findByIdForUpdate(9)).thenReturn(Optional.of(other));
        assertEquals(404, assertThrows(BusinessException.class, () -> service.cancel(9, null)).getHttpStatus());
    }

    @Test
    void managerCancelsOnlyOnAssignedParkings() {
        when(userContext.currentRole()).thenReturn(RoleName.MANAGER);
        when(userContext.assignedParkingIds()).thenReturn(Set.of(2L));
        Reservation r = withId(new Reservation(4, 3, 10, 5, LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5), end, BigDecimal.TEN), 9);
        when(repository.findByIdForUpdate(9)).thenReturn(Optional.of(r));
        when(lookups.spotLabels(List.of(10L))).thenReturn(Map.of(10L, new ReservationLookups.SpotLabel(10, "A-10", 1, "Gare", SpotCategory.STANDARD)));
        assertEquals(404, assertThrows(BusinessException.class, () -> service.cancel(9, "x")).getHttpStatus());

        when(userContext.assignedParkingIds()).thenReturn(Set.of(1L));
        service.cancel(9, "Travaux");  // gestionnaire : même à moins de 15 min
        assertEquals(ReservationStatus.ANNULEE, r.getStatus());
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notifications).notifyUser(eq(r.getUserId()), any(), anyString(), message.capture());  // le conducteur est prévenu
        assertTrue(message.getValue().contains("Travaux"));
    }

    @Test
    void onlyManagementListsConfirmedReservations() {
        assertEquals(403, assertThrows(BusinessException.class, () -> service.confirmed()).getHttpStatus());
        when(userContext.currentRole()).thenReturn(RoleName.MANAGER);
        when(userContext.assignedParkingIds()).thenReturn(Set.of(1L));
        when(lookups.spotsOfParkings(Set.of(1L))).thenReturn(List.of(10L));
        service.confirmed();
        verify(repository).findConfirmed(List.of(10L));
    }

    @Test
    void expiresConfirmedReservationsWithSystemAsAuthor() {
        Reservation r = withId(new Reservation(3, 1, 10, 5, start, end, BigDecimal.TEN), 5);
        when(repository.findToExpire(any())).thenReturn(List.of(r));
        when(pricingService.noShowPenalty(5)).thenReturn(BigDecimal.TEN);
        assertEquals(1, service.expireOverdue());
        verify(notifications).notifyUser(eq(3L), any(), eq("Réservation expirée"), org.mockito.ArgumentMatchers.contains("10.00 DH"));
        assertEquals(ReservationStatus.EXPIREE, r.getStatus());
        ArgumentCaptor<ReservationHistory> history = ArgumentCaptor.forClass(ReservationHistory.class);
        verify(repository).addHistory(history.capture());
        assertEquals(null, history.getValue().getAuthorId());
    }

    @Test
    void extendsOnlyIfTheSpotStaysFree() {
        Reservation r = withId(new Reservation(3, 1, 10, 5, start, end, BigDecimal.TEN), 6);
        when(repository.findByIdForUpdate(6)).thenReturn(Optional.of(r));
        when(lookups.spotLabels(List.of(10L))).thenReturn(Map.of(10L, new ReservationLookups.SpotLabel(10, "A-10", 1, "Gare", SpotCategory.STANDARD)));
        when(repository.countOverlapping(eq(10L), any(), eq(end.plusHours(1)), eq(6L))).thenReturn(1L);
        assertEquals("SPOT_TAKEN", assertThrows(BusinessException.class, () -> service.extend(6, end.plusHours(1))).getCode());

        service.extend(6, end.plusMinutes(30));
        assertEquals(end.plusMinutes(30), r.getEndTime());
        assertEquals(new BigDecimal("16.00"), r.getGuaranteedPrice());

        when(repository.countVehicleOverlapping(eq(1L), any(), eq(end.plusHours(2)), eq(6L))).thenReturn(1L);
        assertEquals("VEHICLE_BUSY", assertThrows(BusinessException.class, () -> service.extend(6, end.plusHours(2))).getCode());
    }

    @Test
    void cannotExtendAfterTheEnd() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        Reservation late = withId(new Reservation(3, 1, 10, 5, now.minusHours(2), now.minusMinutes(1), BigDecimal.TEN), 6);
        when(repository.findByIdForUpdate(6)).thenReturn(Optional.of(late));
        assertEquals("NOT_EXTENDABLE", assertThrows(BusinessException.class, () -> service.extend(6, now.plusHours(1))).getCode());
    }

    @Test
    void refusesArrivalOrExitOutsideOpeningHours() {
        LocalDateTime day = LocalDateTime.now(ZoneOffset.UTC).plusDays(3).withHour(12).withMinute(0).withSecond(0).withNano(0);
        java.time.ZonedDateTime noon = day.atZone(ZoneOffset.UTC).withZoneSameInstant(ReservationService.LOCAL_ZONE);
        java.time.LocalTime t = noon.toLocalTime();
        when(lookups.openingHours(1)).thenReturn(Map.of(noon.getDayOfWeek().name().substring(0, 3),
                List.of(t.toString(), t.plusHours(2).toString())));
        assertEquals(3, service.propose(slot(day, day.plusHours(2))).size());
        assertEquals("PARKING_CLOSED", closed(day.minusMinutes(15), day.plusHours(1)));
        assertEquals("PARKING_CLOSED", closed(day.plusHours(1), day.plusHours(2).plusMinutes(1)));
        assertEquals("PARKING_CLOSED", closed(day.plusDays(1), day.plusDays(1).plusHours(1))); // jour sans horaires
    }

    private ReservationRequest slot(LocalDateTime from, LocalDateTime to) {
        lenient().when(lookups.vehicles(3)).thenReturn(List.of(new ReservationLookups.VehicleOption(1, "A", SpotCategory.STANDARD)));
        return new ReservationRequest(1, from, to, null, null, 1L, null, null);
    }

    private String closed(LocalDateTime from, LocalDateTime to) {
        return assertThrows(BusinessException.class, () -> service.propose(slot(from, to))).getCode();
    }

    @Test
    void noShowPenaltyIsDueOnlyOnceAndNotIfThePriceWasPaid() {
        Reservation r = withId(new Reservation(3, 1, 10, 5, start, end, BigDecimal.TEN), 7);
        when(repository.findById(7)).thenReturn(Optional.of(r));
        assertEquals("NO_PENALTY", assertThrows(BusinessException.class, () -> service.payNoShow(7, "4242")).getCode());
        r.changeStatus(ReservationStatus.EXPIREE);
        lenient().when(pricingService.noShowPenalty(5)).thenReturn(BigDecimal.TEN);
        service.payNoShow(7, "4242");
        verify(payments).chargeNoShow(7, BigDecimal.TEN, "4242");
        when(lookups.settled(List.of(7L))).thenReturn(Set.of(7L));
        assertEquals("NO_PENALTY", assertThrows(BusinessException.class, () -> service.payNoShow(7, "4242")).getCode());
    }

    @Test
    void searchesByNameWithoutPosition() {
        when(lookups.activeParkings("Gar")).thenReturn(List.of(1L));
        assertEquals(10, service.searchParkings(null, null, 2000, null, true, " Gar ").get(0).freeSpots());
        assertEquals(1, service.searchParkings(null, null, 2000, SpotCategory.PMR, true, "Gar").get(0).freeSpots());
        assertEquals(List.of(), service.searchParkings(null, null, 2000, SpotCategory.MOTO, false, "Gar"));
    }

    /** Deux demandes simultanées sur la dernière place : le verrou les fait passer l'une après l'autre, une seule gagne. */
    @Test
    void twoSimultaneousRequestsOnTheLastSpotGiveOneReservationAndOne409() throws Exception {
        when(parkingQuery.findSpots(1)).thenReturn(List.of(new SpotSummary(10, 1, 1, "A-10", SpotCategory.STANDARD, SpotStatus.LIBRE, 10, true)));
        when(lookups.lockVehicle(anyLong(), anyLong())).thenReturn(Optional.of(SpotCategory.STANDARD));
        List<Reservation> booked = Collections.synchronizedList(new ArrayList<>());
        Object spotLock = new Object();
        // Simule la base : le contrôle de chevauchement voit les réservations déjà faites (verrou FOR UPDATE)
        when(repository.countOverlapping(eq(10L), any(), any(), anyLong())).thenAnswer(i -> {
            synchronized (spotLock) {
                return (long) booked.size();
            }
        });
        org.mockito.Mockito.doAnswer(i -> {
            synchronized (spotLock) {
                booked.add(withId(i.getArgument(0), ids.incrementAndGet()));
            }
            return null;
        }).when(repository).add(any());

        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Booking>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            ReservationRequest req = new ReservationRequest(i + 1, start, end, null, null, 1L, null, null);
            String key = "parallel-" + i;
            results.add(pool.submit(() -> {
                go.await();
                synchronized (spotLock) { // verrou pessimiste sur la place : une transaction à la fois
                    return service.reserve(req, key);
                }
            }));
        }
        go.countDown();
        int ok = 0;
        int conflicts = 0;
        for (Future<Booking> f : results) {
            try {
                f.get(10, TimeUnit.SECONDS);
                ok++;
            } catch (java.util.concurrent.ExecutionException e) {
                assertEquals("SPOT_TAKEN", ((BusinessException) e.getCause()).getCode());
                conflicts++;
            }
        }
        pool.shutdown();
        assertEquals(1, ok);
        assertEquals(1, conflicts);
        assertEquals(1, booked.size());
    }
}
