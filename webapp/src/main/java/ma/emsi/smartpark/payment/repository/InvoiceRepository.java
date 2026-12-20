package ma.emsi.smartpark.payment.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.InvoiceSequence;

/** Accès aux factures et à leur numérotation annuelle. */
@ApplicationScoped
public class InvoiceRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Invoice save(Invoice invoice) {
        em.persist(invoice);
        EntityManagers.flush(em);
        return invoice;
    }

    public Optional<Invoice> findById(long id) {
        return Optional.ofNullable(em.find(Invoice.class, id));
    }

    public Optional<Invoice> findByPayment(long paymentId) {
        return em.createQuery("SELECT i FROM Invoice i WHERE i.payment.id = :p", Invoice.class)
                .setParameter("p", paymentId)
                .getResultList().stream().findFirst();
    }

    public List<Invoice> findForPayments(Collection<Long> paymentIds) {
        if (paymentIds.isEmpty()) {
            return List.of();
        }
        return em.createQuery("SELECT i FROM Invoice i JOIN FETCH i.payment WHERE i.payment.id IN :ids"
                        + " ORDER BY i.issuedAt DESC", Invoice.class)
                .setParameter("ids", paymentIds)
                .getResultList();
    }

    /**
     * Numéro suivant pour l'année. La ligne de l'année est verrouillée (PESSIMISTIC_WRITE) jusqu'à la fin de la
     * transaction : deux factures simultanées ne peuvent pas avoir le même numéro.
     */
    public String nextNumber(int year) {
        InvoiceSequence sequence = em.find(InvoiceSequence.class, (short) year, LockModeType.PESSIMISTIC_WRITE);
        if (sequence == null) {
            sequence = new InvoiceSequence(year);
            em.persist(sequence);
        }
        String number = sequence.next();
        EntityManagers.flush(em);
        return number;
    }
}
