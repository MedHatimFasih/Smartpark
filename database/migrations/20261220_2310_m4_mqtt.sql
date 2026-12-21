-- M4 · Intégration MQTT (Idriss)
-- Occupation vue par chaque capteur et messages en double (QoS 1). Aucune donnée supprimée.
-- Dépend de 20261220_1730_m4_iot.sql (table sensor_rejected_message).

-- ---------- sensor : dernière occupation mesurée ----------
-- Ce n'est pas l'état officiel de la place (parking_spot.status, M3) : une mesure ne force jamais une transition.
ALTER TABLE sensor
    ADD COLUMN occupied         BOOLEAN  NULL COMMENT 'Dernière occupation mesurée, NULL = aucune mesure',
    ADD COLUMN last_measured_at DATETIME NULL COMMENT 'Horodatage (UTC, capteur) de cette mesure';

-- ---------- sensor_rejected_message : raison DUPLICATE ----------
-- Même capteur, même horodatage, même valeur : message reçu deux fois.
ALTER TABLE sensor_rejected_message
    MODIFY reason ENUM('UNKNOWN_SENSOR','INVALID_JSON','INVALID_TIMESTAMP','TOPIC_MISMATCH','DUPLICATE','OTHER') NOT NULL;

-- ---------- sensor_measurement : recherche des doublons ----------
ALTER TABLE sensor_measurement
    ADD INDEX ix_measure_dedup (sensor_id, measured_at, occupied);
