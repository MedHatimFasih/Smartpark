-- M3 · Gestion intelligente des places et incidents (Idriss)
-- Auteur des changements d'état, historique des places en écriture seule,
-- suivi complet d'un incident (capteur, réservation, prise en charge, clôture).
-- Aucune donnée supprimée.

-- ---------- spot_status_history : qui a fait le changement ----------
ALTER TABLE spot_status_history
    ADD COLUMN changed_by BIGINT NULL COMMENT 'NULL = système ou capteur' AFTER reason,
    ADD CONSTRAINT fk_spot_history_user FOREIGN KEY (changed_by) REFERENCES user (id),
    ADD CONSTRAINT ck_spot_history_change CHECK (old_status <> new_status);

-- Historique en écriture seule, comme audit_log et reservation_history
CREATE TRIGGER spot_status_history_no_update BEFORE UPDATE ON spot_status_history
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'spot_status_history : modification interdite';
CREATE TRIGGER spot_status_history_no_delete BEFORE DELETE ON spot_status_history
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'spot_status_history : suppression interdite';

-- ---------- incident : lien capteur / réservation, prise en charge et clôture ----------
-- Un incident déjà CLOSED sans date de clôture reçoit sa date de création (rien n'est effacé).
UPDATE incident SET closed_at = created_at WHERE status = 'CLOSED' AND closed_at IS NULL;

ALTER TABLE incident
    ADD COLUMN sensor_id      BIGINT       NULL COMMENT 'Capteur concerné (SENSOR_OFFLINE, SENSOR_ANOMALY)' AFTER spot_id,
    ADD COLUMN reservation_id BIGINT       NULL COMMENT 'Réservation concernée (UNAUTHORIZED_ACCESS, INCONSISTENCY)' AFTER sensor_id,
    ADD COLUMN assigned_to    BIGINT       NULL COMMENT 'Gestionnaire qui traite l''incident' AFTER reported_by,
    ADD COLUMN closed_by      BIGINT       NULL AFTER assigned_to,
    ADD COLUMN resolution     VARCHAR(500) NULL COMMENT 'Commentaire de clôture' AFTER description,
    ADD COLUMN updated_at     DATETIME     NULL ON UPDATE CURRENT_TIMESTAMP AFTER created_at,
    ADD CONSTRAINT fk_incident_sensor FOREIGN KEY (sensor_id) REFERENCES sensor (id),
    ADD CONSTRAINT fk_incident_resa FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    ADD CONSTRAINT fk_incident_assignee FOREIGN KEY (assigned_to) REFERENCES user (id),
    ADD CONSTRAINT fk_incident_closer FOREIGN KEY (closed_by) REFERENCES user (id),
    ADD CONSTRAINT ck_incident_closed CHECK (status <> 'CLOSED' OR closed_at IS NOT NULL),
    ADD CONSTRAINT ck_incident_dates CHECK (closed_at IS NULL OR closed_at >= created_at),
    -- Recherche d'un incident déjà ouvert pour la même place (évite les doublons d'alerte)
    ADD INDEX ix_incident_spot_open (spot_id, type, status),
    ADD INDEX ix_incident_date (created_at);
