package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.BillingLookup;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;

/**
 * Abonnements des conducteurs : formules, souscription payée par la passerelle simulée, abonnement en cours.
 * La remise (15 % par défaut, colonne subscription.discount) est appliquée par M6 via SubscriptionQueryService.
 */
@ApplicationScoped
@Transactional
public class SubscriptionService {

    /** Formules proposées (aucune table de formules dans le schéma : liste fixe du module). */
    public static final List<Plan> PLANS = List.of(
            new Plan("MENSUEL", "Mensuel", new BigDecimal("300.00"), 1, new BigDecimal("0.15")),
            new Plan("TRIMESTRIEL", "Trimestriel", new BigDecimal("810.00"), 3, new BigDecimal("0.15")),
            new Plan("ANNUEL", "Annuel", new BigDecimal("3000.00"), 12, new BigDecimal("0.15")));

    @Inject
    private SubscriptionRepository subscriptions;

    @Inject
    private BillingLookup lookup;

    @Inject
    private PaymentProcessor processor;

    @Inject
    private AccessGuard guard;

    @Transactional(Transactional.TxType.SUPPORTS)
    public List<Plan> plans() {
        return PLANS;
    }

    /** Abonnement actif du conducteur connecté aujourd'hui. */
    @Transactional(Transactional.TxType.SUPPORTS)
    public Optional<Subscription> current() {
        guard.requireRole(RoleName.DRIVER);
        return subscriptions.findActive(guard.currentUserId(), EntityManagers.nowUtc().toLocalDate());
    }

    /**
     * Souscrit à une formule à partir d'aujourd'hui. cardNumber null ou vide : carte simulée enregistrée.
     * Paiement refusé : l'abonnement est annulé (la ligne de paiement FAILED reste visible).
     */
    public PaymentResult subscribe(String planCode, String cardNumber) {
        guard.requireRole(RoleName.DRIVER);
        long userId = guard.currentUserId();
        Plan plan = PLANS.stream().filter(p -> p.getCode().equalsIgnoreCase(planCode)).findFirst()
                .orElseThrow(() -> new BusinessException(400, "VALIDATION_ERROR", "Formule d'abonnement inconnue"));
        LocalDate today = EntityManagers.nowUtc().toLocalDate();
        lookup.lockUser(userId);
        if (subscriptions.findActiveForUpdate(userId, today).isPresent()) {
            throw BusinessException.conflict("ALREADY_SUBSCRIBED", "Vous avez déjà un abonnement actif");
        }
        Subscription subscription = subscriptions.save(new Subscription(userId, plan.getLabel(), today,
                today.plusMonths(plan.getMonths()).minusDays(1), plan.getDiscount(), EntityManagers.nowUtc()));
        String card = cardNumber == null || cardNumber.isBlank() ? SimulatedPaymentGateway.DEFAULT_TEST_CARD : cardNumber;
        PaymentResult result = processor.chargeSubscription(subscription, plan.getPrice(), card);
        if (result.status() != PaymentStatus.SUCCEEDED) {
            subscription.cancel();
            subscriptions.flush();
        }
        return result;
    }

    /** Passe en EXPIRED les abonnements terminés (tâche quotidienne). */
    public int expireEnded() {
        return subscriptions.expireEndedBefore(EntityManagers.nowUtc().toLocalDate());
    }
}
