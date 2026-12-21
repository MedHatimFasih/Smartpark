-- M4 · Simulation IoT, MQTT et WebSocket (Idriss)
-- Historique des associations capteur ↔ place, journal des messages MQTT rejetés,
-- index pour la purge des mesures (90 jours). Aucune donnée supprimée.

-- ---------- sensor : date d'enregistrement ----------
ALTER TABLE sensor
    ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD INDEX ix_sensor_status (status, last_seen_at);

-- ---------- sensor_measurement : purge par date et contrôle de la batterie ----------
ALTER TABLE sensor_measurement
    ADD CONSTRAINT ck_measure_battery CHECK (battery IS NULL OR battery <= 100),
    ADD INDEX ix_measure_purge (measured_at);

-- ---------- Historique des associations capteur ↔ place ----------
-- sensor.spot_id reste l'association courante ; cette table garde toutes les périodes.
CREATE TABLE sensor_assignment (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    sensor_id     BIGINT   NOT NULL,
    spot_id       BIGINT   NOT NULL,
    assigned_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    unassigned_at DATETIME NULL COMMENT 'NULL = association en cours',
    assigned_by   BIGINT   NULL COMMENT 'NULL = système',
    CONSTRAINT fk_assignment_sensor FOREIGN KEY (sensor_id) REFERENCES sensor (id),
    CONSTRAINT fk_assignment_spot FOREIGN KEY (spot_id) REFERENCES parking_spot (id),
    CONSTRAINT fk_assignment_user FOREIGN KEY (assigned_by) REFERENCES user (id),
    CONSTRAINT ck_assignment_dates CHECK (unassigned_at IS NULL OR unassigned_at >= assigned_at),
    INDEX ix_assignment_sensor (sensor_id, assigned_at),
    INDEX ix_assignment_spot (spot_id, assigned_at)
) ENGINE=InnoDB;

-- Les associations qui existent déjà deviennent la période en cours
INSERT INTO sensor_assignment (sensor_id, spot_id, assigned_at)
SELECT id, spot_id, created_at FROM sensor WHERE spot_id IS NOT NULL;

-- ---------- Messages MQTT rejetés ----------
-- Capteur inconnu, JSON invalide, horodatage dans le futur ou trop ancien, topic incohérent.
CREATE TABLE sensor_rejected_message (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    sensor_id   BIGINT        NULL COMMENT 'NULL si le capteur est inconnu',
    sensor_code VARCHAR(40)   NULL COMMENT 'Code lu dans le message, même inconnu',
    topic       VARCHAR(255)  NOT NULL,
    payload     VARCHAR(1000) NULL COMMENT 'Message tronqué à 1000 caractères',
    reason      ENUM('UNKNOWN_SENSOR','INVALID_JSON','INVALID_TIMESTAMP','TOPIC_MISMATCH','OTHER') NOT NULL,
    received_at DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rejected_sensor FOREIGN KEY (sensor_id) REFERENCES sensor (id),
    INDEX ix_rejected_date (received_at),
    INDEX ix_rejected_reason (reason, received_at)
) ENGINE=InnoDB;
