package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.persistence.IdempotencyKeys;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.common.validation.RequestValidator;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.PaymentType;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;
import ma.emsi.smartpark.payment.repository.InvoiceRepository;
import ma.emsi.smartpark.payment.repository.PaymentRepository;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import ma.emsi.smartpark.payment.service.dto.PayableReservation;

/** Espace paiement du conducteur : réservations à payer, paiement, historique, factures. */
@ApplicationScoped
@Transactional
public class DriverBillingService {

    static final String OPERATION = "PAYMENT_CREATE";

    /** Réservations qui doivent être payées (ni annulées ni expirées). */
    private static final Set<String> PAYABLE_STATUSES = Set.of("CONFIRMEE", "EN_COURS", "TERMINEE");

    @Inject
    private BillingLookup lookup;

    @Inject
    private PaymentRepository payments;

    @Inject
    private InvoiceRepository invoices;

    @Inject
    private SubscriptionRepository subscriptions;

    @Inject
    private PaymentProcessor processor;

    @Inject
    private IdempotencyKeys keys;

    @Inject
    private RequestValidator validator;

    @Inject
    private AccessGuard guard;

    /** Ce que le conducteur connecté doit encore payer, avec le nombre de tentatives refusées. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<PayableReservation> payable() {
        guard.requireRole(RoleName.DRIVER);
        return lookup.reservationsOfUser(guard.currentUserId()).stream()
                .filter(r -> PAYABLE_STATUSES.contains(r.status()))
                .map(this::nextDue)
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** Même clé = même paiement : un second envoi rend le premier résultat, sans nouveau débit ni nouvelle tentative. */
    public PaymentResult pay(PayRequest request, String idempotencyKey) {
        guard.requireRole(RoleName.DRIVER);
        validator.validate(request);
        String key = IdempotencyKeys.require(idempotencyKey);
        long userId = guard.currentUserId();
        if (!keys.claim(userId, OPERATION, key, EntityManagers.nowUtc())) {
            Payment existing = keys.resource(userId, OPERATION, key).flatMap(payments::findByIdForUpdate)
                    .filter(p -> request.reservationId().equals(p.getReservationId()))
                    .orElseThrow(() -> BusinessException.conflict("DUPLICATE_REQUEST", "Cette clé a déjà servi pour une autre demande"));
            return PaymentProcessor.result(existing);
        }
        PaymentResult result = pay(request);
        keys.setResource(userId, OPERATION, key, result.paymentId());
        return result;
    }

    /** Paie le prix garanti d'une réservation du conducteur connecté, ou son solde de sortie si le prix est réglé. */
    public PaymentResult pay(PayRequest request) {
        validator.validate(request);
        guard.requireRole(RoleName.DRIVER);
        CardRules.check(request.cardNumber(), request.cardHolder(), request.cardExpiry(), EntityManagers.nowUtc().toLocalDate());
        ReservationInfo reservation = lookup.reservation(request.reservationId())
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (reservation.userId() != guard.currentUserId()) {
            throw AccessGuard.forbidden();
        }
        if (!PAYABLE_STATUSES.contains(reservation.status())) {
            throw BusinessException.conflict("RESERVATION_NOT_PAYABLE", "Cette réservation ne peut plus être payée");
        }
        BigDecimal exitDue = exitDue(reservation);
        if (exitDue.signum() > 0) {
            return processor.chargeReservation(reservation, PaymentPurpose.EXIT, exitDue, request.cardNumber());
        }
        return processor.chargeReservation(reservation, PaymentPurpose.RESERVATION, reservation.price(), request.cardNumber());
    }

    /**
     * Solde laissé à payer à la sortie (M7) : pénalité de retard, et différence de prix si la réservation a été prolongée
     * après son paiement. 0 avant la sortie (l'agent l'encaisse) ou si le prix lui-même n'est pas encore réglé.
     */
    private BigDecimal exitDue(ReservationInfo r) {
        Optional<BigDecimal> paid = payments.findCharges(r.id(), PaymentPurpose.RESERVATION).stream()
                .filter(Payment::isRefundableCharge).map(Payment::getAmount).findFirst();
        if (!"TERMINEE".equals(r.status()) || paid.isEmpty()) {
            return BigDecimal.ZERO;
        }
        return r.price().subtract(paid.get()).max(BigDecimal.ZERO).add(lookup.exitPenalty(r.id()));
    }

    /** Prix garanti, puis solde de sortie ; null si tout est réglé. */
    private PayableReservation nextDue(ReservationInfo r) {
        String label = r.parkingName() + " – place " + r.spotNumber();
        if (!isPaid(r.id(), PaymentPurpose.RESERVATION)) {
            return new PayableReservation(r.id(), label, r.start(), r.end(), r.price(), failures(r.id(), PaymentPurpose.RESERVATION));
        }
        BigDecimal due = exitDue(r);
        if (due.signum() == 0 || isPaid(r.id(), PaymentPurpose.EXIT)) {
            return null;
        }
        return new PayableReservation(r.id(), label + " – solde de sortie", r.start(), r.end(), due,
                failures(r.id(), PaymentPurpose.EXIT));
    }

    private boolean isPaid(long reservationId, PaymentPurpose purpose) {
        return payments.findCharges(reservationId, purpose).stream().anyMatch(Payment::isRefundableCharge);
    }

    private int failures(long reservationId, PaymentPurpose purpose) {
        return (int) payments.findCharges(reservationId, purpose).stream()
                .filter(p -> p.getStatus() == PaymentStatus.FAILED).count();
    }

    /** Toutes les lignes de paiement du conducteur connecté (réservations et abonnements). */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Payment> myPayments() {
        guard.requireRole(RoleName.DRIVER);
        long userId = guard.currentUserId();
        List<Long> reservationIds = lookup.reservationsOfUser(userId).stream().map(ReservationInfo::id).toList();
        return payments.findForTargets(reservationIds, subscriptions.idsOfUser(userId));
    }

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Invoice> myInvoices() {
        List<Long> ids = myPayments().stream().filter(p -> p.getType() == PaymentType.CHARGE).map(Payment::getId).toList();
        return invoices.findForPayments(ids);
    }

    /** Somme payée (débits réussis moins remboursements). */
    public static BigDecimal paidTotal(List<Payment> lines) {
        BigDecimal total = BigDecimal.ZERO;
        for (Payment p : lines) {
            if (p.getType() == PaymentType.CHARGE && p.isRefundableCharge()) {
                total = total.add(p.getAmount());
            } else if (p.getType() == PaymentType.REFUND) {
                total = total.subtract(p.getAmount());
            }
        }
        return total;
    }

    /** PDF d'une facture : le conducteur concerné, le personnel du parking ou un administrateur. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public InvoicePdf invoicePdf(long invoiceId) {
        Invoice invoice = invoices.findById(invoiceId).orElseThrow(() -> BusinessException.notFound("Facture introuvable"));
        Payment payment = invoice.getPayment();
        long ownerId;
        String object;
        if (payment.getReservationId() != null) {
            ReservationInfo reservation = lookup.reservation(payment.getReservationId())
                    .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
            AccessRules.requireReservationAccess(guard, reservation);
            ownerId = reservation.userId();
            object = purposeLabel(payment.getPurpose()) + " – réservation n° " + reservation.id() + ", "
                    + reservation.parkingName() + ", place " + reservation.spotNumber();
        } else {
            Subscription subscription = subscriptions.findById(payment.getSubscriptionId())
                    .orElseThrow(() -> BusinessException.notFound("Abonnement introuvable"));
            ownerId = subscription.getUserId();
            if (!guard.isAdmin() && !(guard.currentRole() == RoleName.DRIVER && guard.currentUserId() == ownerId)) {
                throw AccessGuard.forbidden();
            }
            object = "Abonnement " + subscription.getPlan() + " du " + subscription.getStartDate() + " au "
                    + subscription.getEndDate();
        }
        UserRef owner = lookup.users(List.of(ownerId)).get(ownerId);
        String customer = owner == null ? "Conducteur n° " + ownerId : owner.getFullName() + " <" + owner.getEmail() + ">";
        return new InvoicePdf(invoice.getNumber() + ".pdf", InvoicePdfRenderer.render(invoice, customer, object));
    }

    static String purposeLabel(PaymentPurpose purpose) {
        return switch (purpose) {
            case RESERVATION -> "Stationnement";
            case EXIT -> "Solde de sortie";
            case NO_SHOW -> "Pénalité de non-présentation";
            case SUBSCRIPTION -> "Abonnement";
        };
    }

    /** Fichier PDF prêt à télécharger. */
    public record InvoicePdf(String fileName, byte[] content) {
    }
}
