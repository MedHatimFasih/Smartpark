package ma.emsi.smartpark.common.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import ma.emsi.smartpark.common.error.BusinessException;

/** Petites aides JPA partagées : écriture immédiate avec conflits traduits en 409, heure UTC. */
public final class EntityManagers {

    private EntityManagers() {
    }

    /**
     * Écrit tout de suite en base, dans la transaction en cours.
     * Une modification concurrente (@Version) devient une erreur 409 STALE_DATA au lieu d'une erreur 500 au commit.
     */
    public static void flush(EntityManager em) {
        try {
            em.flush();
        } catch (OptimisticLockException e) {
            throw staleData();
        } catch (PersistenceException e) {
            if (e.getCause() instanceof OptimisticLockException) {
                throw staleData();
            }
            throw e;
        }
    }

    /** Version envoyée par le client différente de la version en base : 409. */
    public static void checkVersion(Integer expected, int actual) {
        if (expected != null && expected != actual) {
            throw staleData();
        }
    }

    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static BusinessException staleData() {
        return BusinessException.conflict("STALE_DATA",
                "Ces données ont été modifiées par quelqu'un d'autre. Rechargez puis recommencez.");
    }
}
