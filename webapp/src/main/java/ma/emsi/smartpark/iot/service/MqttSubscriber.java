package ma.emsi.smartpark.iot.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.enterprise.concurrent.ContextService;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/**
 * Abonné MQTT (client Eclipse Paho), QoS 1, aux topics de MqttTopics : mesures smartpark/+/spots/+/status
 * et disponibilité smartpark/sensors/+/availability (testament "offline" des capteurs).
 * Démarré avec l'application, sans la bloquer : si Mosquitto ne répond pas, nouvel essai chaque minute.
 * Chaque message est traité dans un thread géré par le serveur (Jakarta Concurrency), donc avec transactions.
 * Session propre (cleanSession) : au redémarrage, les mesures envoyées pendant l'arrêt sont perdues, ce qui est voulu
 * (une mesure de plus de 10 min serait refusée) ; les messages de disponibilité retenus sont, eux, renvoyés par le broker.
 */
@Singleton
@Startup
public class MqttSubscriber implements MqttCallbackExtended {

    private static final Logger LOG = Logger.getLogger(MqttSubscriber.class.getName());

    @Inject
    private IotSettings settings;

    @Inject
    private MeasurementIngestionService ingestion;

    @Inject
    private SensorAvailabilityService availability;

    @Resource
    private ManagedExecutorService executor;

    @Resource
    private ContextService contexts;

    /** Traitement d'un message (topic, contenu) dans le contexte de l'application : voir start(). */
    private BiConsumer<String, String> handler;

    private MqttClient client;

    @PostConstruct
    void start() {
        if (!settings.mqttEnabled()) {
            LOG.info("MQTT désactivé (smartpark.mqtt.enabled=false)");
            return;
        }
        // Paho appelle messageArrived depuis son propre thread, inconnu du serveur. Le contexte de l'application est donc
        // capturé ici : sans lui, Payara crée les services sans remplir leurs champs @Inject (NullPointerException).
        handler = contexts.contextualConsumer(this::handle);
        executor.submit(this::connectQuietly);
    }

    /** Nouvel essai si la première connexion a échoué (la reconnexion automatique de Paho prend le relais ensuite). */
    @Schedule(second = "0", minute = "*", hour = "*", persistent = false, info = "smartpark-mqtt-retry")
    public void retry() {
        if (settings.mqttEnabled() && (client == null || !client.isConnected())) {
            connectQuietly();
        }
    }

    public boolean isConnected() {
        return client != null && client.isConnected();
    }

    private synchronized void connectQuietly() {
        if (client != null && client.isConnected()) {
            return;
        }
        try {
            if (client == null) {
                String clientId = settings.mqttClientId().isEmpty()
                        ? "smartpark-server-" + UUID.randomUUID().toString().substring(0, 8) : settings.mqttClientId();
                client = new MqttClient(settings.mqttUrl(), clientId, new MemoryPersistence());
                client.setCallback(this);
            }
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(5);
            options.setKeepAliveInterval(30);
            if (!settings.mqttUsername().isEmpty()) {
                options.setUserName(settings.mqttUsername());
                options.setPassword(settings.mqttPassword().toCharArray());
            }
            client.connect(options);
        } catch (MqttException e) {
            LOG.log(Level.WARNING, "Connexion MQTT impossible à " + settings.mqttUrl() + " : " + e.getMessage()
                    + " (nouvel essai dans une minute)");
        }
    }

    @Override
    public void connectComplete(boolean reconnect, String serverUri) {
        try {
            client.subscribe(new String[] {MqttTopics.STATUS_FILTER, MqttTopics.AVAILABILITY_FILTER},
                    new int[] {IotSettings.QOS, IotSettings.QOS});
            LOG.info(() -> (reconnect ? "Reconnecté" : "Connecté") + " à " + serverUri + ", abonné à "
                    + MqttTopics.STATUS_FILTER + " et " + MqttTopics.AVAILABILITY_FILTER);
        } catch (MqttException e) {
            LOG.log(Level.WARNING, "Abonnement MQTT impossible", e);
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        byte[] bytes = message.getPayload();
        // Message trop gros : seul le début est décodé (il sera rejeté, voir MeasurementIngestionService)
        String payload = new String(bytes, 0, Math.min(bytes.length, IotSettings.MAX_PAYLOAD_BYTES + 1), StandardCharsets.UTF_8);
        executor.submit(() -> handler.accept(topic, payload));
    }

    private void handle(String topic, String payload) {
        try {
            if (MqttTopics.availabilitySensor(topic).isPresent()) {
                availability.onAvailability(topic, payload);
            } else {
                ingestion.ingest(topic, payload);
            }
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Message MQTT non traité sur " + topic, e);
        }
    }

    @Override
    public void connectionLost(Throwable cause) {
        LOG.warning(() -> "Connexion MQTT perdue : " + (cause == null ? "" : cause.getMessage()));
    }

    @Override
    public void deliveryComplete(IMqttDeliveryToken token) {
        // Le serveur ne publie rien.
    }

    @PreDestroy
    void stop() {
        if (client != null) {
            try {
                if (client.isConnected()) {
                    client.disconnect(2000);
                }
                client.close();
            } catch (MqttException e) {
                LOG.log(Level.FINE, "Fermeture MQTT", e);
            }
        }
    }
}
