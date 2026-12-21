package ma.emsi.smartpark.iot.simulator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Réglages du simulateur : options de la ligne de commande, puis variables d'environnement, puis valeurs par défaut.
 * <pre>
 * --broker tcp://localhost:1883   (MQTT_URL)
 * --user / --password             (MQTT_USERNAME / MQTT_PASSWORD, vides = anonyme)
 * --sensors iot-simulator/sensors.csv
 * --interval 30                   secondes entre deux signaux de vie d'un capteur
 * --change 0.1                    probabilité qu'une place change d'état à chaque signal
 * --parking 1                     seulement les capteurs de ce parking
 * --only CAP-0001,CAP-0002        seulement ces capteurs
 * </pre>
 * Les autres mots sont la commande et ses arguments (run, check, scenario libre CAP-0001...).
 */
public record SimulatorConfig(String broker, String username, String password, Path sensorsFile, int intervalSeconds,
                              double changeProbability, Long parkingId, Set<String> only, List<String> command) {

    public static SimulatorConfig parse(String[] args, Map<String, String> env) {
        String broker = env.getOrDefault("MQTT_URL", "tcp://localhost:1883");
        String user = env.getOrDefault("MQTT_USERNAME", "");
        String password = env.getOrDefault("MQTT_PASSWORD", "");
        Path sensors = defaultSensorsFile();
        int interval = 30;
        double change = 0.1;
        Long parking = null;
        Set<String> only = Set.of();
        List<String> command = new ArrayList<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                command.add(a);
                continue;
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("Valeur manquante après " + a);
            }
            String v = args[++i];
            switch (a) {
                case "--broker" -> broker = v;
                case "--user" -> user = v;
                case "--password" -> password = v;
                case "--sensors" -> sensors = Path.of(v);
                case "--interval" -> interval = Integer.parseInt(v);
                case "--change" -> change = Double.parseDouble(v);
                case "--parking" -> parking = Long.parseLong(v);
                case "--only" -> only = Set.of(v.split(",")).stream().map(String::strip).map(String::toUpperCase)
                        .collect(Collectors.toSet());
                default -> throw new IllegalArgumentException("Option inconnue : " + a);
            }
        }
        if (interval < 1 || interval > 3600) {
            throw new IllegalArgumentException("--interval : entre 1 et 3600 secondes");
        }
        if (change < 0 || change > 1) {
            throw new IllegalArgumentException("--change : entre 0 et 1");
        }
        if (command.isEmpty()) {
            command.add("run");
        }
        return new SimulatorConfig(broker, user, password, sensors, interval, change, parking, only, List.copyOf(command));
    }

    /** Capteurs retenus par --parking et --only. */
    public List<SensorDefinition> filter(List<SensorDefinition> all) {
        return all.stream()
                .filter(s -> parkingId == null || s.parkingId() == parkingId)
                .filter(s -> only.isEmpty() || only.contains(s.code()))
                .toList();
    }

    /** sensors.csv du simulateur, qu'on lance depuis Smartpark ou depuis iot-simulator. */
    private static Path defaultSensorsFile() {
        Path fromRoot = Path.of("iot-simulator", "sensors.csv");
        return fromRoot.toFile().exists() ? fromRoot : Path.of("sensors.csv");
    }
}
