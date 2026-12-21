-- M9 · Notifications, partie gestionnaire (Idriss)
-- Les alertes du gestionnaire restent des lignes de la table notification (pas de table en double) :
-- on y ajoute le parking, l'incident et la gravité. Les seuils d'alerte vont dans alert_setting.
-- Aucune donnée supprimée.

-- ---------- notification : contexte des alertes gestionnaire ----------
ALTER TABLE notification
    ADD COLUMN parking_id  BIGINT NULL COMMENT 'Parking concerné (alertes gestionnaire)' AFTER user_id,
    ADD COLUMN incident_id BIGINT NULL COMMENT 'Incident à traiter, s''il existe' AFTER parking_id,
    ADD COLUMN severity    ENUM('INFO','WARNING','CRITICAL') NOT NULL DEFAULT 'INFO' AFTER type,
    ADD CONSTRAINT fk_notification_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    ADD CONSTRAINT fk_notification_incident FOREIGN KEY (incident_id) REFERENCES incident (id),
    -- Anti-rafale : dernière alerte du même type pour ce parking (délai de cooldown)
    ADD INDEX ix_notification_alert (parking_id, type, created_at),
    -- Cloche : notifications non lues d'un utilisateur
    ADD INDEX ix_notification_unread (user_id, is_read, created_at);

-- ---------- Seuils et activation des alertes, par parking ----------
-- parking_id NULL = réglage global, utilisé quand le parking n'a pas de réglage propre.
CREATE TABLE alert_setting (
    id                       BIGINT AUTO_INCREMENT PRIMARY KEY,
    parking_id               BIGINT   NULL COMMENT 'NULL = réglage global',
    scope_id                 BIGINT AS (COALESCE(parking_id, 0)) STORED COMMENT '0 = global',
    occupancy_threshold      TINYINT UNSIGNED NOT NULL DEFAULT 90 COMMENT 'Alerte au-delà de ce taux (%)',
    sensor_offline_seconds   INT      NOT NULL DEFAULT 90 COMMENT 'Capteur OFFLINE sans message depuis',
    cooldown_minutes         INT      NOT NULL DEFAULT 15 COMMENT 'Délai minimal entre deux alertes identiques',
    notify_sensor_offline    BOOLEAN  NOT NULL DEFAULT TRUE,
    notify_inconsistency     BOOLEAN  NOT NULL DEFAULT TRUE,
    notify_access_refused    BOOLEAN  NOT NULL DEFAULT TRUE,
    notify_high_occupancy    BOOLEAN  NOT NULL DEFAULT TRUE,
    updated_at               DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    updated_by               BIGINT   NULL,
    CONSTRAINT fk_alert_setting_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    CONSTRAINT fk_alert_setting_user FOREIGN KEY (updated_by) REFERENCES user (id),
    CONSTRAINT uq_alert_setting_scope UNIQUE (scope_id),
    CONSTRAINT ck_alert_occupancy CHECK (occupancy_threshold BETWEEN 1 AND 100),
    CONSTRAINT ck_alert_offline CHECK (sensor_offline_seconds >= 30),
    CONSTRAINT ck_alert_cooldown CHECK (cooldown_minutes >= 0)
) ENGINE=InnoDB;

-- Réglage global du cahier des charges : occupation > 90 %, OFFLINE après 90 s
INSERT INTO alert_setting (parking_id) VALUES (NULL);
