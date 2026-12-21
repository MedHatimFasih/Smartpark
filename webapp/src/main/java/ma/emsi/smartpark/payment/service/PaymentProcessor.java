package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;
import ma.emsi.smartpark.payment.repository.InvoiceRepository;
import ma.emsi.smartpark.payment.repository.PaymentRepository;

/**
 * Cœur du paiement : tentative (3 au plus par réservation et par motif), appel de la passerelle,
 * facture en cas de succès, notification du conducteur. Les contrôles d'accès sont faits par l'appelant.
 * Un refus n'est pas une exception : la ligne FAILED est enregistrée et la transaction validée.
 */
@ApplicationScoped
@Transactional
public class PaymentProcessor {

    public static final int MAX_ATTEMPTS = 3;

    @Inject
    private PaymentRepository payments;

    @Inject
    private BillingLookup lookup;

    @Inject
    private InvoiceRepository invoices;

    @Inject
    private PaymentGateway gateway;

    @Inject
    private DriverNotifier notifier;

    @Inject
    private AccessGuard guard;

    /** Débit lié à une réservation (RESERVATION, EXIT ou NO_SHOW). */
    public PaymentResult chargeReservation(ReservationInfo reservation, PaymentPurpose purpose, BigDecimal amount,
                                           String cardNumber) {
        if (purpose == PaymentPurpose.SUBSCRIPTION) {
            throw new IllegalArgumentException("SUBSCRIPTION passe par chargeSubscription");
        }
        BigDecimal value = checkAmount(amount);
        // Double clic ou deux onglets : la seconde demande attend ici, puis voit le paiement de la première.
        if ("ANNULEE".equals(lookup.lockReservation(reservation.id()))) {
            throw BusinessException.conflict("RESERVATION_NOT_PAYABLE", "Cette réservation ne peut plus être payée");
        }
        List<Payment> previous = payments.findChargesForUpdate(reservation.id(), purpose);
        if (previous.stream().anyMatch(Payment::isRefundableCharge)) {
            throw BusinessException.conflict("ALREADY_PAID", "Ce paiement a déjà été réglé");
        }
        long failed = previous.stream().filter(p -> p.getStatus() == PaymentStatus.FAILED).count();
        if (failed >= MAX_ATTEMPTS) {
            throw BusinessException.conflict("MAX_ATTEMPTS",
                    "Trois tentatives ont échoué : le paiement est bloqué, contactez le gestionnaire du parking");
        }
        if (previous.stream().anyMatch(p -> p.getStatus() == PaymentStatus.PENDING)) {
            throw BusinessException.conflict("PAYMENT_IN_PROGRESS", "Un paiement est déjà en cours pour cette réservation");
        }
        LocalDateTime now = EntityManagers.nowUtc();
        Payment payment = payments.save(Payment.charge(reservation.id(), null, purpose, value, (int) failed + 1,
                CardRules.last4(cardNumber), now));
        boolean ok = process(payment, cardNumber, purpose == PaymentPurpose.RESERVATION ? value : BigDecimal.ZERO,
                purpose == PaymentPurpose.RESERVATION ? BigDecimal.ZERO : value);
        String label = "réservation n° " + reservation.id() + " (" + reservation.parkingName() + ")";
        if (ok) {
            notifier.notify(reservation.userId(), NotificationType.PAYMENT_SUCCEEDED, "Paiement accepté",
                    value + " MAD payés pour la " + label + ".");
        } else {
            int left = MAX_ATTEMPTS - payment.getAttempt();
            notifier.notify(reservation.userId(), NotificationType.PAYMENT_FAILED, "Paiement refusé",
                    payment.getFailureReason() + " – " + label + ". Tentatives restantes : " + left + ".");
        }
        return result(payment);
    }

    /** Débit d'un abonnement (une seule tentative : en cas de refus, l'abonnement est annulé par l'appelant). */
    public PaymentResult chargeSubscription(Subscription subscription, BigDecimal amount, String cardNumber) {
        BigDecimal value = checkAmount(amount);
        Payment payment = payments.save(Payment.charge(null, subscription.getId(), PaymentPurpose.SUBSCRIPTION, value, 1,
                CardRules.last4(cardNumber), EntityManagers.nowUtc()));
        boolean ok = process(payment, cardNumber, value, BigDecimal.ZERO);
        notifier.notify(subscription.getUserId(), ok ? NotificationType.PAYMENT_SUCCEEDED : NotificationType.PAYMENT_FAILED,
                ok ? "Abonnement activé" : "Paiement de l'abonnement refusé",
                ok ? "Abonnement " + subscription.getPlan() + " actif jusqu'au " + subscription.getEndDate() + "."
                        : payment.getFailureReason());
        return result(payment);
    }

    private boolean process(Payment payment, String cardNumber, BigDecimal parkingAmount, BigDecimal penalty) {
        PaymentGateway.Response response = gateway.authorize(cardNumber, payment.getAmount());
        payments.audit(guard.currentUserIdOrNull(), "PAYMENT", response.approved(), DriverBillingService.purposeLabel(payment.getPurpose())
                + " : " + payment.getAmount() + " MAD, " + (payment.getReservationId() == null
                ? "abonnement n° " + payment.getSubscriptionId() : "réservation n° " + payment.getReservationId())
                + (response.approved() ? "" : " (" + response.message() + ")"));
        LocalDateTime now = EntityManagers.nowUtc();
        if (!response.approved()) {
            payment.fail(response.transactionRef(), response.message(), now);
            payments.flush();
            return false;
        }
        payment.succeed(response.transactionRef(), now);
        payments.flush();
        invoices.save(new Invoice(payment, invoices.nextNumber(now.getYear()), parkingAmount, BigDecimal.ZERO, penalty, now));
        return true;
    }

    private static BigDecimal checkAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(new BigDecimal("100000")) >= 0) {
            throw new BusinessException(400, "VALIDATION_ERROR", "Montant à payer invalide");
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    static PaymentResult result(Payment payment) {
        String message = payment.getStatus() == PaymentStatus.SUCCEEDED ? "Paiement accepté" : payment.getFailureReason();
        return new PaymentResult(payment.getId(), payment.getStatus(), message);
    }
}
