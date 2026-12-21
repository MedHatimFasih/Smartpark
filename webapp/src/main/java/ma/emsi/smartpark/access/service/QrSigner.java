package ma.emsi.smartpark.access.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import ma.emsi.smartpark.access.model.Direction;

/**
 * Jeton du QR Code : réservation-parking-sens-échéance-nonce-signature, signé en HMAC-SHA256.
 * Chiffres, lettres A-F et tirets : court dans le QR et possible à saisir à la main.
 */
@ApplicationScoped
public class QrSigner {

    /** 128 bits de signature : infalsifiable, et moitié moins de caractères à saisir. */
    private static final int SIGNATURE_BYTES = 16;
    private static final Pattern FORMAT =
            Pattern.compile("(\\d{1,18})-(\\d{1,18})-([ES])-([0-9A-F]{1,9})-([0-9A-F]{16})-([0-9A-F]{32})");
    private static final HexFormat HEX = HexFormat.of().withUpperCase();
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Contenu du jeton. expiresAt en UTC, à la seconde. */
    public record Payload(long reservationId, long parkingId, Direction direction, LocalDateTime expiresAt, String nonce) {
    }

    private final byte[] key;

    public QrSigner() {
        this(System.getenv("SMARTPARK_QR_SECRET"));
    }

    /** base64Secret : au moins 32 octets encodés en Base64. */
    QrSigner(String base64Secret) {
        if (base64Secret == null || base64Secret.isBlank()) {
            // shortcut: sans SMARTPARK_QR_SECRET, clé tirée au démarrage ; un QR imprimé meurt au redémarrage. La définir au déploiement.
            key = new byte[32];
            RANDOM.nextBytes(key);
        } else {
            key = Base64.getDecoder().decode(base64Secret.strip());
            if (key.length < 32) {
                throw new IllegalStateException("SMARTPARK_QR_SECRET : 32 octets au moins");
            }
        }
    }

    public static String newNonce() {
        byte[] bytes = new byte[8];
        RANDOM.nextBytes(bytes);
        return HEX.formatHex(bytes);
    }

    public String sign(Payload p) {
        String text = p.reservationId() + "-" + p.parkingId() + "-" + p.direction().code() + "-"
                + Long.toHexString(p.expiresAt().toEpochSecond(ZoneOffset.UTC)).toUpperCase(Locale.ROOT) + "-" + p.nonce();
        return text + "-" + signature(text);
    }

    /** Contenu du jeton, ou vide s'il est illisible ou modifié. Espaces et minuscules acceptés (saisie manuelle). */
    public Optional<Payload> verify(String token) {
        String clean = token == null || token.length() > 300 ? "" : token.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        Matcher m = FORMAT.matcher(clean);
        if (!m.matches()) {
            return Optional.empty();
        }
        String expected = signature(clean.substring(0, m.start(6) - 1));
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.US_ASCII), m.group(6).getBytes(StandardCharsets.US_ASCII))) {
            return Optional.empty();
        }
        return Optional.of(new Payload(Long.parseLong(m.group(1)), Long.parseLong(m.group(2)),
                Direction.EXIT.code().equals(m.group(3)) ? Direction.EXIT : Direction.ENTRY,
                LocalDateTime.ofEpochSecond(Long.parseLong(m.group(4), 16), 0, ZoneOffset.UTC), m.group(5)));
    }

    private String signature(String text) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HEX.formatHex(Arrays.copyOf(mac.doFinal(text.getBytes(StandardCharsets.US_ASCII)), SIGNATURE_BYTES));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponible", e);
        }
    }
}
