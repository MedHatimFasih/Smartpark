package ma.emsi.smartpark.payment.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import ma.emsi.smartpark.contract.SubscriptionQueryService;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.repository.SubscriptionRepository;

/** Contrat SubscriptionQueryService (utilisé par M6 pour la réduction abonné). Lecture seule. */
@ApplicationScoped
@Transactional(Transactional.TxType.SUPPORTS)
public class SubscriptionQueryServiceImpl implements SubscriptionQueryService {

    @Inject
    private SubscriptionRepository subscriptions;

    @Override
    public Optional<BigDecimal> activeDiscount(long userId, LocalDate day) {
        if (day == null) {
            return Optional.empty();
        }
        return subscriptions.findActive(userId, day).map(Subscription::getDiscount);
    }
}
