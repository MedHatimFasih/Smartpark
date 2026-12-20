package ma.emsi.smartpark.auth.service;

import org.mindrot.jbcrypt.BCrypt;

/** Hachage des mots de passe avec BCrypt. */
public final class PasswordHasher {

    private static final int COST = 12;

    private PasswordHasher() {
    }

    public static String hash(String password) {
        return BCrypt.hashpw(password, BCrypt.gensalt(COST));
    }

    public static boolean matches(String password, String hash) {
        return password != null && hash != null && BCrypt.checkpw(password, hash);
    }
}
