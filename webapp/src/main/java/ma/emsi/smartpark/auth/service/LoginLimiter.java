package ma.emsi.smartpark.auth.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Limite les connexions ratées d'une même adresse IP, même sur des comptes différents (429).
 * Complète le blocage d'un compte après 5 échecs, fait par LoginService. Limite aussi les demandes de mot de passe oublié.
 */
// shortcut: compteurs en mémoire, remis à zéro au redémarrage ; les mettre en base s'il y a un jour plusieurs serveurs
@Named
@ApplicationScoped
public class LoginLimiter {

    /** Assez haut pour plusieurs personnes derrière la même adresse (école, bureau). */
    static final int MAX_FAILURES = 20;
    static final int MAX_RESET_REQUESTS = 5;
    static final Duration WINDOW = Duration.ofMinutes(5);

    private final Map<String, Deque<Instant>> failures = new HashMap<>();

    /** Compte l'essai avant de vérifier le mot de passe : des essais envoyés en même temps ne passent pas la limite. */
    public synchronized boolean tryAcquire(String ipAddress, Instant now) {
        return tryAcquire(ipAddress, MAX_FAILURES, now);
    }

    /** Mot de passe oublié : compteur séparé de celui des connexions. */
    public synchronized boolean tryAcquireReset(String ipAddress, Instant now) {
        return tryAcquire("reset " + ipAddress, MAX_RESET_REQUESTS, now);
    }

    private boolean tryAcquire(String key, int max, Instant now) {
        purge(now);
        Deque<Instant> attempts = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        if (attempts.size() >= max) {
            return false;
        }
        attempts.addLast(now);
        return true;
    }

    /** Connexion réussie : l'essai ne compte pas. */
    public synchronized void release(String ipAddress) {
        Deque<Instant> attempts = failures.get(ipAddress);
        if (attempts != null) {
            attempts.pollLast();
        }
    }

    /** Pour la page login-error.xhtml. */
    public synchronized boolean isBlocked(String ipAddress) {
        purge(Instant.now());
        return failures.getOrDefault(ipAddress, new ArrayDeque<>()).size() >= MAX_FAILURES;
    }

    private void purge(Instant now) {
        Instant oldest = now.minus(WINDOW);
        failures.values().removeIf(attempts -> {
            attempts.removeIf(t -> t.isBefore(oldest));
            return attempts.isEmpty();
        });
    }
}
