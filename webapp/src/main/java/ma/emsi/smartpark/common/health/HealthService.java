package ma.emsi.smartpark.common.health;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Vérifie la connexion à MySQL. Utilisé par l'API et par la page d'accueil. */
@Named("health")
@ApplicationScoped
public class HealthService {

    private static final Logger LOG = Logger.getLogger(HealthService.class.getName());

    @PersistenceContext(unitName = "smartparkPU")
    private EntityManager em;

    public boolean isDatabaseUp() {
        try {
            em.createNativeQuery("SELECT 1").getSingleResult();
            return true;
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "MySQL ne répond pas", e);
            return false;
        }
    }
}
