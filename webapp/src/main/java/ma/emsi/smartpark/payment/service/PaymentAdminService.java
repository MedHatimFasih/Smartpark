package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.model.SubscriptionStatus;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import ma.emsi.smartpark.payment.service.dto.RefundRequest;

/**
 * Suivi des paiements et remboursements (administrateur : tout ; gestionnaire : paiements des réservations de
 * ses parkings, abonnements exclus car ils ne sont liés à aucun parking).
 */
@ApplicationScoped
@Transactional
public class PaymentAdminService {

    @Inject
    private PaymentRepository payments;

    @Inject
    private SubscriptionRepository subscriptions;

    @Inject
    private BillingLookup lookup;

    @Inject
    private DriverNotifier notifier;

    @Inject
    private RequestValidator validator;

    @Inject
    private AccessGuard guard;

    /** Ligne vue par l'administration : paiement, conducteur et parking. */
    public record Row(Payment payment, UserRef driver, Long parkingId, String parkingName) {
    }

    /** Lignes de la période [from, to] (jours inclus, UTC), dans la limite de PaymentRepository.MAX_ROWS. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Row> list(LocalDate from, LocalDate to) {
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        if (from != null && to != null && to.isBefore(from)) {
            throw new BusinessException(400, "VALIDATION_ERROR", "La date de fin précède la date de début");
        }
        List<Payment> lines = payments.findBetween(from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay());
        Map<Long, ReservationInfo> reservations = lookup.reservations(lines.stream()
                .map(Payment::getReservationId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, Subscription> subs = subscriptions.findAllById(lines.stream()
                        .map(Payment::getSubscriptionId).filter(Objects::nonNull).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subscription::getId, s -> s));
        Set<Long> userIds = new HashSet<>();
        reservations.values().forEach(r -> userIds.add(r.userId()));
        subs.values().forEach(s -> userIds.add(s.getUserId()));
        Map<Long, UserRef> users = lookup.users(userIds);

        List<Row> rows = new ArrayList<>();
        for (Payment p : lines) {
            if (p.getReservationId() != null) {
                ReservationInfo r = reservations.get(p.getReservationId());
                if (r != null && guard.canAccessParking(r.parkingId())) {
                    rows.add(new Row(p, users.get(r.userId()), r.parkingId(), r.parkingName()));
                }
            } else if (guard.isAdmin()) {
                Subscription s = subs.get(p.getSubscriptionId());
                rows.add(new Row(p, s == null ? null : users.get(s.getUserId()), null, null));
            }
        }
        return rows;
    }

    /**
     * Rembourse tout ou partie d'un débit réussi. La somme des remboursements ne dépasse jamais le débit ;
     * remboursé en entier, le débit passe en REFUNDED. Le débit est verrouillé pendant l'opération.
     */
    public Payment refund(long paymentId, RefundRequest request) {
        validator.validate(request);
        guard.requireRole(RoleName.ADMIN, RoleName.MANAGER);
        Payment charge = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> BusinessException.notFound("Paiement introuvable"));
        long ownerId = requireRefundScope(charge);
        if (charge.getStatus() == PaymentStatus.REFUNDED) {
            throw BusinessException.conflict("ALREADY_REFUNDED", "Ce paiement a déjà été remboursé en totalité");
        }
        if (!charge.isRefundableCharge()) {
            throw BusinessException.conflict("NOT_REFUNDABLE", "Seul un paiement accepté peut être remboursé");
        }
        BigDecimal remaining = charge.getAmount().subtract(payments.refundedTotal(charge.getId()));
        BigDecimal amount = request.amount().setScale(2, java.math.RoundingMode.HALF_UP);
        if (amount.compareTo(remaining) > 0) {
            throw new BusinessException(400, "REFUND_TOO_HIGH", "Remboursement maximal : " + remaining + " MAD");
        }
        return refund(charge, amount, remaining, request.reason().trim(), ownerId);
    }

    /** Annulation à temps par le conducteur : remboursement complet, sans passer par le gestionnaire. */
    BigDecimal refundCancelled(ReservationInfo reservation) {
        for (Payment charge : payments.findChargesForUpdate(reservation.id(), PaymentPurpose.RESERVATION)) {
            BigDecimal remaining = charge.getStatus() == PaymentStatus.SUCCEEDED
                    ? charge.getAmount().subtract(payments.refundedTotal(charge.getId())) : BigDecimal.ZERO;
            if (remaining.signum() > 0) {
                refund(charge, remaining, remaining, "Réservation n° " + reservation.id() + " annulée par le conducteur", reservation.userId());
                return remaining;
            }
        }
        return BigDecimal.ZERO;
    }

    private Payment refund(Payment charge, BigDecimal amount, BigDecimal remaining, String reason, long ownerId) {
        String ref = "SIM-R-" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 18).toUpperCase();
        Payment refund = payments.save(Payment.refundOf(charge, amount, reason, guard.currentUserId(), ref,
                EntityManagers.nowUtc()));
        if (amount.compareTo(remaining) == 0) {
            charge.markRefunded();
            if (charge.getSubscriptionId() != null) { // remboursé en entier : plus de remise abonné
                subscriptions.findById(charge.getSubscriptionId())
                        .filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE).ifPresent(Subscription::cancel);
            }
            payments.flush();
        }
        payments.audit(guard.currentUserId(), "REFUND", true, amount + " MAD, paiement n° " + charge.getId() + " : " + reason);
        notifier.notify(ownerId, NotificationType.PAYMENT_SUCCEEDED, "Remboursement effectué",
                amount + " MAD remboursés sur le paiement n° " + charge.getId() + ". Motif : " + reason
                        + (charge.getSubscriptionId() != null && charge.getStatus() == PaymentStatus.REFUNDED ? ". Votre abonnement est arrêté." : ""));
        return refund;
    }

    /** Conducteur concerné, après contrôle du périmètre de l'utilisateur connecté. */
    private long requireRefundScope(Payment charge) {
        if (charge.getReservationId() != null) {
            ReservationInfo r = lookup.reservation(charge.getReservationId())
                    .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
            guard.requireParkingAccess(r.parkingId());
            return r.userId();
        }
        guard.requireRole(RoleName.ADMIN);
        return subscriptions.findById(charge.getSubscriptionId())
                .orElseThrow(() -> BusinessException.notFound("Abonnement introuvable")).getUserId();
    }
}
