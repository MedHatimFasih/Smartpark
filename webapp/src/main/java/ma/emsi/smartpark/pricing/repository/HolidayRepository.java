package ma.emsi.smartpark.pricing.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import ma.emsi.smartpark.common.persistence.EntityManagers;
import ma.emsi.smartpark.pricing.model.Holiday;

/** Accès au calendrier des jours fériés. */
@ApplicationScoped
public class HolidayRepository {

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public Holiday save(Holiday holiday) {
        em.persist(holiday);
        EntityManagers.flush(em);
        return holiday;
    }

    public void delete(Holiday holiday) {
        em.remove(holiday);
        EntityManagers.flush(em);
    }

    public Optional<Holiday> findById(long id) {
        return Optional.ofNullable(em.find(Holiday.class, id));
    }

    public boolean isHoliday(LocalDate day) {
        return em.createQuery("SELECT COUNT(h) FROM Holiday h WHERE h.day = :day", Long.class)
                .setParameter("day", day)
                .getSingleResult() > 0;
    }

    public List<Holiday> findFrom(LocalDate from) {
        return em.createQuery("SELECT h FROM Holiday h WHERE h.day >= :from ORDER BY h.day", Holiday.class)
                .setParameter("from", from)
                .getResultList();
    }
}
