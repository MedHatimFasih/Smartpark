package ma.emsi.smartpark.iot.simulator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Simulateur IoT de SmartPark (M4) : un capteur virtuel par place, publié sur Mosquitto.
 * Il ne touche jamais à MySQL : la liste des capteurs vient de sensors.csv (voir sensors-export.sql).
 * <pre>
 * mvn -pl iot-simulator compile exec:java                                    mode run (par défaut)
 * mvn -pl iot-simulator compile exec:java -Dexec.args="check"                test de connexion
 * mvn -pl iot-simulator compile exec:java -Dexec.args="scenario libre CAP-0001"
 * mvn -pl iot-simulator compile exec:java -Dexec.args="run --parking 1 --interval 10"
 * </pre>
 * Mode run : chaque capteur envoie son état toutes les 30 s (signal de vie) et change d'état au hasard.
 * Une console permet de jouer les scénarios sur un capteur (taper « aide »).
 */
public final class SimulatorApp {

    private static final PrintStream OUT = System.out;

    private SimulatorApp() {
    }

    public static void main(String[] args) throws Exception {
        SimulatorConfig config;
        try {
            config = SimulatorConfig.parse(args, System.getenv());
        } catch (IllegalArgumentException e) {
            OUT.println("Erreur : " + e.getMessage());
            usage();
            System.exit(2);
            return;
        }
        String command = config.command().get(0).toLowerCase();
        switch (command) {
            case "check" -> check(config);
            case "run" -> run(config);
            case "scenario" -> scenario(config);
            default -> {
                usage();
                System.exit(2);
            }
        }
    }

    /** Connexion à Mosquitto, puis déconnexion. */
    private static void check(SimulatorConfig config) throws MqttException {
        try (MqttClient client = new MqttClient(config.broker(), "smartpark-sim-check", new MemoryPersistence())) {
            MqttConnectOptions options = new MqttConnectOptions();
            options.setConnectionTimeout(5);
            if (!config.username().isEmpty()) {
                options.setUserName(config.username());
                options.setPassword(config.password().toCharArray());
            }
            client.connect(options);
            OUT.println("Connexion à Mosquitto réussie : " + config.broker());
            client.disconnect();
        }
    }

    /** scenario {libre|occupee|deconnecte|invalide|doublon|rebond} CODE : connexion, scénario, puis arrêt. */
    private static void scenario(SimulatorConfig config) throws Exception {
        if (config.command().size() != 3) {
            usage();
            System.exit(2);
        }
        Scenario scenario = Scenario.of(config.command().get(1))
                .orElseThrow(() -> new IllegalArgumentException("Scénario inconnu : " + config.command().get(1)));
        SensorDefinition definition = find(load(config), config.command().get(2));
        VirtualSensor sensor = new VirtualSensor(definition, config);
        sensor.connect();
        OUT.println(definition.code() + " connecté (parking " + definition.parkingId() + ", place " + definition.spotId() + ")");
        scenario.play(sensor, OUT);
        if (scenario != Scenario.DECONNECTE) {
            sensor.close();
        } else {
            // Laisse au broker le temps de publier le testament
            Thread.sleep(500);
        }
        OUT.println("Scénario « " + scenario.command() + " » terminé");
    }

    private static void run(SimulatorConfig config) throws Exception {
        List<SensorDefinition> definitions = config.filter(load(config));
        if (definitions.isEmpty()) {
            OUT.println("Aucun capteur à simuler (vérifier " + config.sensorsFile() + ", --parking et --only)");
            return;
        }
        Map<String, VirtualSensor> sensors = new LinkedHashMap<>();
        for (SensorDefinition d : definitions) {
            VirtualSensor sensor = new VirtualSensor(d, config);
            sensor.connect();
            sensors.put(d.code(), sensor);
        }
        OUT.println(sensors.size() + " capteur(s) connecté(s) à " + config.broker() + ", signal de vie toutes les "
                + config.intervalSeconds() + " s. Taper « aide ».");

        ScheduledExecutorService timer = Executors.newScheduledThreadPool(2);
        long periodMs = config.intervalSeconds() * 1000L;
        for (VirtualSensor sensor : sensors.values()) {
            // Départs étalés sur une période : pas de rafale de messages
            long delay = ThreadLocalRandom.current().nextLong(periodMs);
            timer.scheduleAtFixedRate(() -> tick(sensor, config), delay, periodMs, TimeUnit.MILLISECONDS);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            timer.shutdownNow();
            sensors.values().forEach(VirtualSensor::close);
        }));
        console(sensors, config);
        timer.shutdownNow();
        sensors.values().forEach(VirtualSensor::close);
        OUT.println("Simulateur arrêté");
    }

    private static void tick(VirtualSensor sensor, SimulatorConfig config) {
        synchronized (sensor) {
            if (!sensor.isConnected()) {
                return;
            }
            try {
                if (ThreadLocalRandom.current().nextDouble() < config.changeProbability()) {
                    String payload = sensor.set(!sensor.isOccupied());
                    OUT.println(sensor.definition().code() + " change → " + payload);
                } else {
                    sensor.heartbeat();
                }
            } catch (MqttException e) {
                OUT.println(sensor.definition().code() + " : envoi impossible (" + e.getMessage() + ")");
            }
        }
    }

    /** Console du mode run. Lit l'entrée standard jusqu'à « quitter » ou la fin du flux. */
    private static void console(Map<String, VirtualSensor> sensors, SimulatorConfig config) throws IOException {
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = in.readLine()) != null) {
            String[] words = line.strip().split("\\s+");
            if (words[0].isEmpty()) {
                continue;
            }
            String verb = words[0].toLowerCase();
            if (verb.equals("quitter") || verb.equals("quit") || verb.equals("exit")) {
                return;
            }
            if (verb.equals("aide") || verb.equals("help")) {
                consoleHelp();
                continue;
            }
            if (verb.equals("etat")) {
                sensors.values().forEach(s -> OUT.println(s.definition().code() + " place " + s.definition().spotId()
                        + (s.isConnected() ? (s.isOccupied() ? " occupée" : " libre") : " déconnecté")
                        + ", batterie " + s.battery() + " %"));
                continue;
            }
            if (words.length != 2) {
                OUT.println("Commande : <action> <code capteur>. Taper « aide ».");
                continue;
            }
            VirtualSensor sensor = sensors.get(words[1].toUpperCase());
            if (sensor == null) {
                OUT.println("Capteur inconnu du simulateur : " + words[1]);
                continue;
            }
            synchronized (sensor) {
                try {
                    if (verb.equals("reconnecte")) {
                        sensor.connect();
                        OUT.println(sensor.definition().code() + " reconnecté → " + sensor.heartbeat());
                        continue;
                    }
                    if (!sensor.isConnected()) {
                        OUT.println(sensor.definition().code() + " est déconnecté : « reconnecte " + words[1] + " » d'abord");
                        continue;
                    }
                    Scenario.of(verb).ifPresentOrElse(s -> playQuietly(s, sensor),
                            () -> OUT.println("Action inconnue : " + verb + ". Taper « aide »."));
                } catch (MqttException e) {
                    OUT.println("Erreur MQTT : " + e.getMessage());
                }
            }
        }
    }

    private static void playQuietly(Scenario scenario, VirtualSensor sensor) {
        try {
            scenario.play(sensor, OUT);
        } catch (MqttException e) {
            OUT.println("Erreur MQTT : " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static List<SensorDefinition> load(SimulatorConfig config) throws IOException {
        if (!config.sensorsFile().toFile().exists()) {
            throw new IOException("Fichier des capteurs introuvable : " + config.sensorsFile().toAbsolutePath()
                    + " (le créer avec iot-simulator/sensors-export.sql)");
        }
        return SensorDefinition.load(config.sensorsFile());
    }

    private static SensorDefinition find(List<SensorDefinition> all, String code) {
        return all.stream().filter(d -> d.code().equalsIgnoreCase(code)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Capteur absent de sensors.csv : " + code));
    }

    private static void consoleHelp() {
        OUT.println("""
                Actions sur un capteur (ex. : occupee CAP-0001)
                  libre CODE        la place se libère
                  occupee CODE      un véhicule arrive
                  deconnecte CODE   panne : coupure sans prévenir, le broker publie "offline"
                  reconnecte CODE   le capteur revient
                  invalide CODE     envoie des messages invalides (tous rejetés)
                  doublon CODE      envoie deux fois le même message
                  rebond CODE       7 changements en quelques secondes
                Autres : etat, aide, quitter""");
    }

    private static void usage() {
        OUT.println("""
                Usage : SimulatorApp [run|check|scenario <nom> <code>] [options]
                  scénarios : libre, occupee, deconnecte, invalide, doublon, rebond
                  options   : --broker URL --user U --password P --sensors FICHIER
                              --interval SECONDES --change 0..1 --parking ID --only CAP-0001,CAP-0002""");
    }
}
