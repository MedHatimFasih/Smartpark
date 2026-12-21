package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.PaymentService;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.PaymentPurpose;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.BillingLookup.ReservationInfo;
import ma.emsi.smartpark.payment.repository.PaymentRepository;

/**
 * Contrat PaymentService (utilisé par M5 à la réservation et par M7 à la sortie).
 * Tant que la réservation n'est pas payée, le débit est le paiement de la réservation ; ensuite c'est
 * le solde de sortie (EXIT).
 */
@ApplicationScoped
@Transactional
public class PaymentServiceImpl implements PaymentService {

    @Inject
    private BillingLookup lookup;

    @Inject
    private PaymentRepository payments;

    @Inject
    private PaymentProcessor processor;

    @Inject
    private PaymentAdminService refunds;

    @Inject
    private AccessGuard guard;

    @Override
    public PaymentResult charge(long reservationId, BigDecimal amount, String testCardNumber) {
        ReservationInfo reservation = lookup.reservation(reservationId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        AccessRules.requireReservationAccess(guard, reservation);
        boolean reservationPaid = payments.findCharges(reservationId, PaymentPurpose.RESERVATION).stream()
                .anyMatch(p -> p.isRefundableCharge());
        PaymentPurpose purpose = reservationPaid ? PaymentPurpose.EXIT : PaymentPurpose.RESERVATION;
        return processor.chargeReservation(reservation, purpose, amount, testCardNumber);
    }

    /** Pénalité de non-présentation (appelée par M5 quand une réservation expire). */
    public PaymentResult chargeNoShow(long reservationId, BigDecimal penalty, String testCardNumber) {
        ReservationInfo reservation = lookup.reservation(reservationId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        AccessRules.requireReservationAccess(guard, reservation);
        return processor.chargeReservation(reservation, PaymentPurpose.NO_SHOW, penalty, testCardNumber);
    }

    @Override
    public BigDecimal refundCancelled(long reservationId) {
        ReservationInfo reservation = lookup.reservation(reservationId)
                .orElseThrow(() -> BusinessException.notFound("Réservation introuvable"));
        if (reservation.userId() != guard.currentUserId()) {
            throw AccessGuard.forbidden();
        }
        return refunds.refundCancelled(reservation);
    }
}
