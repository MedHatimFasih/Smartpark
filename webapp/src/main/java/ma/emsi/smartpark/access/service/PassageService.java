package ma.emsi.smartpark.access.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.access.model.Direction;
import ma.emsi.smartpark.access.model.ParkingSession;
import ma.emsi.smartpark.access.repository.AccessRepository;
import ma.emsi.smartpark.access.repository.AccessRepository.Nonce;
import ma.emsi.smartpark.access.service.AccessRefused.Reason;
import ma.emsi.smartpark.access.service.PassageResult.Outcome;
import ma.emsi.smartpark.access.service.QrSigner.Payload;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.ReservationStatus;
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

/** Entrée ou sortie dans une seule transaction : tout est enregistré, ou rien. Les droits sont contrôlés par AccessService. */
@ApplicationScoped
public class PassageService {

    private static final Duration ENTRY_BEFORE = Duration.ofMinutes(15);

    @Inject
    private QrSigner signer;

    @Inject
    private AccessRepository access;

    @Inject
    private ReservationAccessService reservations;

    @Inject
    private SpotQueryService spots;

    @Inject
    private SpotStateService spotStates;

    @Inject
    private PricingService pricing;

    @Inject
    private PaymentService payments;

    static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
    }

    @Transactional
    public PassageResult pass(ScanRequest request, long agentId) {
        Payload qr = signer.verify(request.token()).orElseThrow(() -> new AccessRefused(Reason.INVALID_QR, null, null));
        // Verrou : deux scans du même QR passent l'un après l'autre, le second voit le code déjà utilisé
        ReservationAccess r = reservations.lock(qr.reservationId())
                .orElseThrow(() -> new AccessRefused(Reason.INVALID_QR, null, null));
        LocalDateTime now = nowUtc();
        check(qr, r, request, now);
        return qr.direction() == Direction.ENTRY ? enter(r, agentId, now) : exit(r, request, agentId, now);
    }

    /** Contrôles du cahier des charges. */
    private void check(Payload qr, ReservationAccess r, ScanRequest request, LocalDateTime now) {
        if (request.reservationId() != null && request.reservationId() != r.id()) {
            throw refused(Reason.INVALID_QR, r);
        }
        if (qr.parkingId() != request.parkingId() || r.parkingId() != request.parkingId()) {
            // Sans la place : elle n'est pas dans le parking où l'incident est créé
            throw new AccessRefused(Reason.WRONG_PARKING, r.id(), null);
        }
        if (request.expected() != null && request.expected() != qr.direction()) {
            throw refused(Reason.WRONG_DIRECTION, r);
        }
        Nonce nonce = access.lockNonce(r.id(), qr.direction()).filter(n -> n.value().equals(qr.nonce()))
                .orElseThrow(() -> refused(Reason.INVALID_QR, r));
        if (nonce.used()) {
            throw refused(Reason.ALREADY_USED, r);
        }
        if (r.status() != (qr.direction() == Direction.ENTRY ? ReservationStatus.CONFIRMEE : ReservationStatus.EN_COURS)) {
            throw refused(Reason.NOT_ACTIVE, r);
        }
        if (now.isAfter(qr.expiresAt())) {
            throw refused(Reason.EXPIRED, r);
        }
        if (qr.direction() == Direction.ENTRY && now.isBefore(r.start().minus(ENTRY_BEFORE))) {
            throw refused(Reason.TOO_EARLY, r);
        }
    }

    private PassageResult enter(ReservationAccess r, long agentId, LocalDateTime now) {
        SpotStatus status = spotStatus(r);
        if (status != SpotStatus.LIBRE && status != SpotStatus.RESERVEE) {
            throw BusinessException.conflict("SPOT_NOT_FREE", "La place " + r.spotNumber() + " est "
                    + (status == SpotStatus.OCCUPEE ? "encore occupée" : "indisponible") + " : prévenez le gestionnaire");
        }
        String reason = "Entrée, réservation n° " + r.id();
        if (status == SpotStatus.LIBRE) {
            // M3 n'autorise pas LIBRE → OCCUPEE : on passe par RESERVEE
            spotStates.changeStatus(r.spotId(), SpotStatus.RESERVEE, StatusSource.RESERVATION, reason);
        }
        spotStates.changeStatus(r.spotId(), SpotStatus.OCCUPEE, StatusSource.AGENT, reason);
        access.add(new ParkingSession(r.id(), now, agentId));
        access.markUsed(r.id(), Direction.ENTRY, now);
        reservations.enter(r.id(), agentId);
        access.audit(agentId, "ACCESS_ENTRY", true, place(r));
        return new PassageResult(Outcome.ENTRY, r.id(), r.parkingName(), r.spotNumber(), now, null, null, null,
                null, null, null, null, null);
    }

    private PassageResult exit(ReservationAccess r, ScanRequest request, long agentId, LocalDateTime now) {
        ParkingSession session = access.session(r.id())
                .orElseThrow(() -> BusinessException.conflict("NO_SESSION", "Aucune entrée enregistrée pour cette réservation"));
        long late = Math.max(0, minutesUp(r.end(), now));
        BigDecimal penalty = pricing.latePenalty(r.pricingRuleId(), r.category(), late);
        Optional<BigDecimal> paidPrice = access.paidPrice(r.id());
        // Prix déjà payé puis réservation prolongée : la différence s'ajoute au solde de sortie
        BigDecimal exitDue = paidPrice.map(p -> r.guaranteedPrice().subtract(p).max(BigDecimal.ZERO)).orElse(BigDecimal.ZERO).add(penalty);
        BigDecimal priceDue = paidPrice.isPresent() ? BigDecimal.ZERO : r.guaranteedPrice();
        BigDecimal due = priceDue.add(exitDue);
        String message = null;
        if (request.cardNumber() != null) {
            // D'abord le prix, puis le solde (différence et pénalité) : M8 fait une facture pour chacun
            for (BigDecimal amount : List.of(priceDue, exitDue)) {
                if (amount.signum() == 0) {
                    continue;
                }
                PaymentResult paid = payments.charge(r.id(), amount, request.cardNumber());
                message = paid.message();
                if (paid.status() != PaymentStatus.SUCCEEDED) {
                    break;
                }
                due = due.subtract(amount);
            }
        }
        BigDecimal finalAmount = r.guaranteedPrice().add(penalty);
        Outcome outcome = due.signum() > 0 && !request.payLater() ? Outcome.PAYMENT_REQUIRED : Outcome.EXIT;
        if (outcome == Outcome.EXIT) {
            session.close(now, agentId, penalty, finalAmount);
            access.markUsed(r.id(), Direction.EXIT, now);
            reservations.exit(r.id(), agentId, late > 0 ? "Sortie avec " + late + " min de dépassement" : null);
            if (spotStatus(r) == SpotStatus.OCCUPEE) {
                spotStates.changeStatus(r.spotId(), SpotStatus.LIBRE, StatusSource.AGENT, "Sortie, réservation n° " + r.id());
            }
            access.audit(agentId, "ACCESS_EXIT", true, place(r) + ", montant " + finalAmount + " DH"
                    + (due.signum() > 0 ? ", reste dû " + due + " DH" : ""));
        }
        return new PassageResult(outcome, r.id(), r.parkingName(), r.spotNumber(), session.getEntryTime(), now,
                minutesUp(session.getEntryTime(), now), late, r.guaranteedPrice(), penalty, finalAmount, due, message);
    }

    private SpotStatus spotStatus(ReservationAccess r) {
        return spots.findById(r.spotId()).orElseThrow(() -> BusinessException.notFound("Place introuvable")).status();
    }

    /** Minutes entamées entre deux instants. */
    static long minutesUp(LocalDateTime from, LocalDateTime to) {
        return Math.floorDiv(Duration.between(from, to).toSeconds() + 59, 60L);
    }

    private static String place(ReservationAccess r) {
        return "Réservation n° " + r.id() + ", " + r.parkingName() + ", place " + r.spotNumber();
    }

    private static AccessRefused refused(Reason reason, ReservationAccess r) {
        return new AccessRefused(reason, r.id(), r.spotId());
    }
}
