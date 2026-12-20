package ma.emsi.smartpark.iot.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import jakarta.annotation.Resource;
import jakarta.ejb.Schedule;
import jakarta.ejb.Singleton;
import jakarta.ejb.Startup;
import jakarta.enterprise.concurrent.ManagedExecutorService;
import jakarta.inject.Inject;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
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
 * Abonné MQTT (client Eclipse Paho) au topic smartpark/+/spots/+/status, QoS 1.
 * Démarré avec l'application, sans la bloquer : si Mosquitto ne répond pas, nouvel essai chaque minute.
 * Chaque message est traité dans un thread géré par le serveur (Jakarta Concurrency), donc avec transactions.
 */
@Singleton
@Startup
public class MqttSubscriber implements MqttCallbackExtended {

    private static final Logger LOG = Logger.getLogger(MqttSubscriber.class.getName());
    private static final int QOS = 1;

    @Inject
    private IotSettings settings;

    @Inject
    private MeasurementIngestionService ingestion;

    @Resource
    private ManagedExecutorService executor;

    private MqttClient client;

    @PostConstruct
    void start() {
        if (!settings.mqttEnabled()) {
            LOG.info("MQTT désactivé (smartpark.mqtt.enabled=false)");
            return;
        }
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
                client = new MqttClient(settings.mqttUrl(), "smartpark-server-" + UUID.randomUUID().toString().substring(0, 8),
                        new MemoryPersistence());
                client.setCallback(this);
            }
            MqttConnectOptions options = new MqttConnectOptions();
            options.setAutomaticReconnect(true);
            options.setCleanSession(true);
            options.setConnectionTimeout(5);
            options.setKeepAliveInterval(30);
            client.connect(options);
        } catch (MqttException e) {
            LOG.log(Level.WARNING, "Connexion MQTT impossible à " + settings.mqttUrl() + " : " + e.getMessage()
                    + " (nouvel essai dans une minute)");
        }
    }

    @Override
    public void connectComplete(boolean reconnect, String serverUri) {
        try {
            client.subscribe(IotSettings.TOPIC_FILTER, QOS);
            LOG.info(() -> (reconnect ? "Reconnecté" : "Connecté") + " à " + serverUri + ", abonné à " + IotSettings.TOPIC_FILTER);
        } catch (MqttException e) {
            LOG.log(Level.WARNING, "Abonnement MQTT impossible", e);
        }
    }

    @Override
    public void messageArrived(String topic, MqttMessage message) {
        String payload = new String(message.getPayload(), StandardCharsets.UTF_8);
        executor.submit(() -> {
            try {
                ingestion.ingest(topic, payload);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Message MQTT non traité sur " + topic, e);
            }
        });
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
