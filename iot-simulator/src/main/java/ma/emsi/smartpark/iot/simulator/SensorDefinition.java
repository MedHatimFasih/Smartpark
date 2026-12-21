package ma.emsi.smartpark.iot.simulator;

import java.io.IOException;
import java.io.Reader;
import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Capteur simulé : son code et la place qu'il surveille (association faite dans l'application, page Capteurs).
 * Fichier sensors.csv : une ligne code;parkingId;spotId, lignes vides et commentaires (#) ignorés.
 */
public record SensorDefinition(String code, long parkingId, long spotId) {

    public SensorDefinition {
        if (code == null || !code.matches("[A-Za-z0-9_-]{3,40}")) {
            throw new IllegalArgumentException("Code de capteur invalide : " + code);
        }
        code = code.toUpperCase();
    }

    public String statusTopic() {
        return SensorTopics.status(parkingId, spotId);
    }

    public String availabilityTopic() {
        return SensorTopics.availability(code);
    }

    public static List<SensorDefinition> load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return parse(reader);
        }
    }

    /** Lit le CSV ; une ligne mal formée arrête la lecture avec son numéro. */
    public static List<SensorDefinition> parse(Reader reader) throws IOException {
        List<SensorDefinition> list = new ArrayList<>();
        BufferedReader in = new BufferedReader(reader);
        String line;
        int number = 0;
        while ((line = in.readLine()) != null) {
            number++;
            String text = line.strip();
            if (text.isEmpty() || text.startsWith("#")) {
                continue;
            }
            String[] parts = text.split("[;,]");
            try {
                if (parts.length != 3) {
                    throw new IllegalArgumentException("3 colonnes attendues : code;parkingId;spotId");
                }
                list.add(new SensorDefinition(parts[0].strip(), Long.parseLong(parts[1].strip()),
                        Long.parseLong(parts[2].strip())));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Ligne " + number + " : " + e.getMessage(), e);
            }
        }
        return list;
    }
}
