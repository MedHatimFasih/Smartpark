package ma.emsi.smartpark.access.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.model.ParkingSession;
import ma.emsi.smartpark.access.repository.AccessRepository;
import ma.emsi.smartpark.access.repository.AccessRepository.Nonce;
import ma.emsi.smartpark.access.service.AccessRefused.Reason;
import ma.emsi.smartpark.access.service.PassageResult.Outcome;
import ma.emsi.smartpark.access.service.QrSigner.Payload;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.PaymentService;
import ma.emsi.smartpark.contract.PricingService;
import ma.emsi.smartpark.contract.ReservationAccessService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.SpotStateService;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.contract.dto.ReservationAccess;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PassageServiceTest {

    private static final long AGENT = 5;
    private static final long PARKING = 1;
    private static final String NONCE = "0123456789ABCDEF";
    private static final String CARD = "4242424242424242";
    private static final BigDecimal PRICE = new BigDecimal("20.00");
    private static final BigDecimal PENALTY = new BigDecimal("7.50");

    @Spy private QrSigner signer = new QrSigner(null);
    @Mock private AccessRepository access;
    @Mock private ReservationAccessService reservations;
    @Mock private SpotQueryService spots;
    @Mock private SpotStateService spotStates;
    @Mock private PricingService pricing;
    @Mock private PaymentService payments;
    @InjectMocks private PassageService service;

    private final LocalDateTime now = PassageService.nowUtc();

    @BeforeEach
    void setUp() {
        lenient().when(access.lockNonce(anyLong(), any())).thenReturn(Optional.of(new Nonce(NONCE, false)));
        lenient().when(pricing.latePenalty(anyLong(), any(), anyLong())).thenReturn(BigDecimal.ZERO);
        lenient().when(access.session(10)).thenReturn(Optional.of(new ParkingSession(10, now.minusMinutes(90), AGENT)));
        spot(SpotStatus.LIBRE);
    }

    private void spot(SpotStatus status) {
        lenient().when(spots.findById(7)).thenReturn(Optional.of(
                new SpotSummary(7, PARKING, 1, "A-001", SpotCategory.STANDARD, status, 10, true)));
    }

    private void reservation(ReservationStatus status, LocalDateTime start, LocalDateTime end) {
        lenient().when(reservations.lock(10)).thenReturn(Optional.of(new ReservationAccess(10, 7, "A-001", SpotCategory.STANDARD,
                PARKING, "Parking test", start, end, status, PRICE, 3)));
    }

    private void confirmed() {
        reservation(ReservationStatus.CONFIRMEE, now, now.plusHours(1));
    }

    private void parked(LocalDateTime end) {
        reservation(ReservationStatus.EN_COURS, now.minusHours(2), end);
        spot(SpotStatus.OCCUPEE);
    }

    private String token(Direction direction, LocalDateTime expiresAt) {
        return signer.sign(new Payload(10, PARKING, direction, expiresAt, NONCE));
    }

    private PassageResult scan(Direction direction, String card, boolean later) {
        return service.pass(new ScanRequest(PARKING, token(direction, now.plusHours(1)), null, null, card, later), AGENT);
    }

    private void assertRefused(Reason reason, ScanRequest request) {
        assertEquals(reason, assertThrows(AccessRefused.class, () -> service.pass(request, AGENT)).getReason());
        verify(access, never()).markUsed(anyLong(), any(), any());
        verify(spotStates, never()).changeStatus(anyLong(), any(), any(), any());
    }

    private void assertRefused(Reason reason, Direction direction) {
        assertRefused(reason, new ScanRequest(PARKING, token(direction, now.plusHours(1)), null, null, null, false));
    }

    @Test
    void entreeOccupeLaPlaceEtOuvreLaSession() {
        confirmed();
        assertEquals(Outcome.ENTRY, scan(Direction.ENTRY, null, false).outcome());
        InOrder order = inOrder(spotStates);
        order.verify(spotStates).changeStatus(eq(7L), eq(SpotStatus.RESERVEE), eq(StatusSource.RESERVATION), anyString());
        order.verify(spotStates).changeStatus(eq(7L), eq(SpotStatus.OCCUPEE), eq(StatusSource.AGENT), anyString());
        verify(access).add(any(ParkingSession.class));
        verify(access).markUsed(eq(10L), eq(Direction.ENTRY), any());
        verify(reservations).enter(10, AGENT);
    }

    @Test
    void entreeImpossibleSurPlaceOccupee() {
        confirmed();
        spot(SpotStatus.OCCUPEE);
        assertEquals("SPOT_NOT_FREE", assertThrows(BusinessException.class, () -> scan(Direction.ENTRY, null, false)).getCode());
        verify(reservations, never()).enter(anyLong(), anyLong());
    }

    @Test
    void refusDuCahierDesCharges() {
        confirmed();
        assertRefused(Reason.INVALID_QR, new ScanRequest(PARKING, "faux", null, null, null, false));
        assertRefused(Reason.WRONG_PARKING, new ScanRequest(2, token(Direction.ENTRY, now.plusHours(1)), null, null, null, false));
        assertRefused(Reason.WRONG_DIRECTION,
                new ScanRequest(PARKING, token(Direction.ENTRY, now.plusHours(1)), Direction.EXIT, 10L, null, false));
        assertRefused(Reason.INVALID_QR,
                new ScanRequest(PARKING, token(Direction.ENTRY, now.plusHours(1)), Direction.ENTRY, 11L, null, false));
        assertRefused(Reason.EXPIRED, new ScanRequest(PARKING, token(Direction.ENTRY, now.minusSeconds(5)), null, null, null, false));
        assertRefused(Reason.NOT_ACTIVE, Direction.EXIT);

        reservation(ReservationStatus.ANNULEE, now, now.plusHours(1));
        assertRefused(Reason.NOT_ACTIVE, Direction.ENTRY);
        reservation(ReservationStatus.CONFIRMEE, now.plusMinutes(17), now.plusHours(1));
        assertRefused(Reason.TOO_EARLY, Direction.ENTRY);

        confirmed();
        when(access.lockNonce(10, Direction.ENTRY)).thenReturn(Optional.of(new Nonce("FFFFFFFFFFFFFFFF", false)));
        assertRefused(Reason.INVALID_QR, Direction.ENTRY);
        when(access.lockNonce(10, Direction.ENTRY)).thenReturn(Optional.of(new Nonce(NONCE, true)));
        assertRefused(Reason.ALREADY_USED, Direction.ENTRY);
    }

    @Test
    void entreePossible15MinutesAvant() {
        reservation(ReservationStatus.CONFIRMEE, now.plusMinutes(14), now.plusHours(1));
        assertEquals(Outcome.ENTRY, scan(Direction.ENTRY, null, false).outcome());
    }

    @Test
    void sortiePayeeALHeure() {
        parked(now.plusMinutes(10));
        when(access.paidPrice(10)).thenReturn(Optional.of(PRICE));
        PassageResult result = scan(Direction.EXIT, null, false);
        assertEquals(Outcome.EXIT, result.outcome());
        assertEquals(PRICE, result.finalAmount());
        assertEquals(0, result.due().signum());
        assertEquals(0, result.lateMinutes());
        verify(reservations).exit(10, AGENT, null);
        verify(spotStates).changeStatus(eq(7L), eq(SpotStatus.LIBRE), eq(StatusSource.AGENT), anyString());
        verify(payments, never()).charge(anyLong(), any(), any());
    }

    @Test
    void sortieApresProlongationDemandeLaDifference() {
        parked(now.plusMinutes(10));
        when(access.paidPrice(10)).thenReturn(Optional.of(PRICE.subtract(new BigDecimal("4.50"))));
        PassageResult result = scan(Direction.EXIT, null, false);
        assertEquals(Outcome.PAYMENT_REQUIRED, result.outcome());
        assertEquals(0, new BigDecimal("4.50").compareTo(result.due()));
    }

    @Test
    void sortieEnRetardSansCarteResteFermee() {
        parked(now.minusMinutes(20));
        when(access.paidPrice(10)).thenReturn(Optional.of(PRICE));
        when(pricing.latePenalty(eq(3L), eq(SpotCategory.STANDARD), anyLong())).thenReturn(PENALTY);
        PassageResult result = scan(Direction.EXIT, null, false);
        assertEquals(Outcome.PAYMENT_REQUIRED, result.outcome());
        assertEquals(new BigDecimal("27.50"), result.finalAmount());
        assertEquals(0, PENALTY.compareTo(result.due()));
        verify(reservations, never()).exit(anyLong(), anyLong(), any());
        verify(access, never()).markUsed(anyLong(), any(), any());
    }

    @Test
    void sortieEncaisseLePrixPuisLaPenalite() {
        parked(now.minusMinutes(20));
        when(pricing.latePenalty(anyLong(), any(), anyLong())).thenReturn(PENALTY);
        when(payments.charge(eq(10L), any(), eq(CARD))).thenReturn(new PaymentResult(1, PaymentStatus.SUCCEEDED, "Paiement accepté"));
        assertEquals(Outcome.EXIT, scan(Direction.EXIT, CARD, false).outcome());
        InOrder order = inOrder(payments);
        order.verify(payments).charge(10, PRICE, CARD);
        order.verify(payments).charge(10, PENALTY, CARD);
    }

    @Test
    void carteRefuseeGardeLaBarriereFermee() {
        parked(now.minusMinutes(20));
        when(pricing.latePenalty(anyLong(), any(), anyLong())).thenReturn(PENALTY);
        when(payments.charge(anyLong(), any(), any())).thenReturn(new PaymentResult(1, PaymentStatus.FAILED, "Refusé"));
        PassageResult result = scan(Direction.EXIT, CARD, false);
        assertEquals(Outcome.PAYMENT_REQUIRED, result.outcome());
        assertEquals("Refusé", result.message());
        verify(payments, times(1)).charge(anyLong(), any(), any());
        verify(reservations, never()).exit(anyLong(), anyLong(), any());
    }

    @Test
    void payerPlusTardLaisseSortir() {
        parked(now.plusMinutes(10));
        PassageResult result = scan(Direction.EXIT, null, true);
        assertEquals(Outcome.EXIT, result.outcome());
        assertEquals(0, PRICE.compareTo(result.due()));
        assertNull(result.message());
    }

    @Test
    void minutesEntamees() {
        assertEquals(0, PassageService.minutesUp(now, now));
        assertEquals(1, PassageService.minutesUp(now, now.plusSeconds(1)));
        assertEquals(1, PassageService.minutesUp(now, now.plusSeconds(60)));
        assertEquals(-5, PassageService.minutesUp(now, now.minusMinutes(5)));
    }

    /** Le verrou remplace ici SELECT … FOR UPDATE ; le vrai verrou MySQL est vérifié sur l'application déployée. */
    @Test
    void deuxScansSimultanesUneSeuleEntree() throws Exception {
        confirmed();
        ReservationAccess found = reservations.lock(10).orElseThrow();
        ReentrantLock row = new ReentrantLock();
        AtomicBoolean used = new AtomicBoolean();
        when(reservations.lock(10)).thenAnswer(i -> {
            row.lock();
            return Optional.of(found);
        });
        when(access.lockNonce(10, Direction.ENTRY)).thenAnswer(i -> Optional.of(new Nonce(NONCE, used.get())));
        doAnswer(i -> {
            used.set(true);
            return null;
        }).when(access).markUsed(anyLong(), any(), any());
        lenient().doNothing().when(access).audit(anyLong(), anyString(), anyBoolean(), anyString());

        Callable<String> scan = () -> {
            try {
                return scan(Direction.ENTRY, null, false).outcome().name();
            } catch (AccessRefused e) {
                return e.getReason().name();
            } finally {
                row.unlock();
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> results = pool.invokeAll(List.of(scan, scan));
            List<String> outcomes = List.of(results.get(0).get(), results.get(1).get()).stream().sorted().toList();
            assertEquals(List.of("ALREADY_USED", "ENTRY"), outcomes);
        } finally {
            pool.shutdownNow();
        }
        verify(reservations, times(1)).enter(10, AGENT);
    }
}
