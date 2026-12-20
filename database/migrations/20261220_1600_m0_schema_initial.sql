-- SmartPark : schéma initial (26 tables). Script déjà fusionné = ne plus jamais le modifier.
-- Dates et heures en UTC. Montants en DECIMAL(10,2).

-- ---------- Identité et accès ----------
CREATE TABLE role (
    id   BIGINT AUTO_INCREMENT PRIMARY KEY,
    name ENUM('ADMIN','MANAGER','DRIVER','AGENT') NOT NULL UNIQUE
) ENGINE=InnoDB;

CREATE TABLE user (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id       BIGINT       NOT NULL,
    email         VARCHAR(190) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt',
    full_name     VARCHAR(120) NOT NULL,
    phone         VARCHAR(20)  NULL,
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_logins INT          NOT NULL DEFAULT 0,
    locked_until  DATETIME     NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_role FOREIGN KEY (role_id) REFERENCES role (id)
) ENGINE=InnoDB;

CREATE TABLE vehicle (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id  BIGINT      NOT NULL,
    plate    VARCHAR(20) NOT NULL UNIQUE,
    category ENUM('STANDARD','PMR','ELECTRIQUE','MOTO') NOT NULL DEFAULT 'STANDARD',
    brand    VARCHAR(60) NULL,
    CONSTRAINT fk_vehicle_user FOREIGN KEY (user_id) REFERENCES user (id)
) ENGINE=InnoDB;

CREATE TABLE refresh_token (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT   NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE COMMENT 'SHA-256, jamais le jeton en clair',
    expires_at DATETIME NOT NULL,
    revoked    BOOLEAN  NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES user (id)
) ENGINE=InnoDB;

-- ---------- Infrastructure ----------
CREATE TABLE parking (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    address       VARCHAR(255) NOT NULL,
    latitude      DECIMAL(9,6) NOT NULL,
    longitude     DECIMAL(9,6) NOT NULL,
    opening_hours JSON         NULL COMMENT 'Horaires par jour, ex. {"MON":["07:00","23:00"]}',
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    deleted_at    DATETIME     NULL,
    version       INT          NOT NULL DEFAULT 0,
    CONSTRAINT ck_parking_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT ck_parking_lon CHECK (longitude BETWEEN -180 AND 180),
    INDEX ix_parking_position (latitude, longitude)
) ENGINE=InnoDB;

CREATE TABLE parking_staff (
    user_id    BIGINT NOT NULL,
    parking_id BIGINT NOT NULL,
    staff_role ENUM('MANAGER','AGENT') NOT NULL,
    PRIMARY KEY (user_id, parking_id),
    CONSTRAINT fk_staff_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT fk_staff_parking FOREIGN KEY (parking_id) REFERENCES parking (id)
) ENGINE=InnoDB;

CREATE TABLE parking_zone (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    parking_id BIGINT      NOT NULL,
    code       VARCHAR(20) NOT NULL,
    label      VARCHAR(80) NOT NULL,
    floor      INT         NOT NULL DEFAULT 0,
    CONSTRAINT fk_zone_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    CONSTRAINT uq_zone_code UNIQUE (parking_id, code)
) ENGINE=InnoDB;

CREATE TABLE parking_spot (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    zone_id         BIGINT      NOT NULL,
    number          VARCHAR(10) NOT NULL,
    category        ENUM('STANDARD','PMR','ELECTRIQUE','MOTO') NOT NULL DEFAULT 'STANDARD',
    status          ENUM('LIBRE','RESERVEE','OCCUPEE','INDISPONIBLE') NOT NULL DEFAULT 'LIBRE',
    walking_meters  INT         NOT NULL DEFAULT 0 COMMENT 'Critère m du score',
    active          BOOLEAN     NOT NULL DEFAULT TRUE,
    deleted_at      DATETIME    NULL,
    version         INT         NOT NULL DEFAULT 0 COMMENT 'Verrouillage optimiste',
    CONSTRAINT fk_spot_zone FOREIGN KEY (zone_id) REFERENCES parking_zone (id),
    CONSTRAINT uq_spot_number UNIQUE (zone_id, number),
    INDEX ix_spot_status (zone_id, status)
) ENGINE=InnoDB;

CREATE TABLE pricing_rule (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    parking_id          BIGINT        NULL COMMENT 'NULL = règle globale',
    version             INT           NOT NULL,
    valid_from          DATETIME      NOT NULL,
    valid_to            DATETIME      NULL,
    rate_standard       DECIMAL(10,2) NOT NULL DEFAULT 8.00,
    rate_pmr            DECIMAL(10,2) NOT NULL DEFAULT 8.00,
    rate_electrique     DECIMAL(10,2) NOT NULL DEFAULT 12.00,
    rate_moto           DECIMAL(10,2) NOT NULL DEFAULT 4.00,
    k_occupancy_low     DECIMAL(4,2)  NOT NULL DEFAULT 0.90 COMMENT 'moins de 50 %',
    k_occupancy_normal  DECIMAL(4,2)  NOT NULL DEFAULT 1.00 COMMENT '50 à 79 %',
    k_occupancy_high    DECIMAL(4,2)  NOT NULL DEFAULT 1.25 COMMENT '80 à 94 %',
    k_occupancy_full    DECIMAL(4,2)  NOT NULL DEFAULT 1.50 COMMENT '95 % et plus',
    k_hour_off_peak     DECIMAL(4,2)  NOT NULL DEFAULT 0.80 COMMENT '22:00-06:59',
    k_hour_peak         DECIMAL(4,2)  NOT NULL DEFAULT 1.20 COMMENT '08:00-09:59 et 17:00-18:59',
    k_sunday_holiday    DECIMAL(4,2)  NOT NULL DEFAULT 0.90,
    discount_subscriber DECIMAL(4,2)  NOT NULL DEFAULT 0.15,
    discount_long_stay  DECIMAL(4,2)  NOT NULL DEFAULT 0.10 COMMENT 'plus de 6 h',
    discount_max        DECIMAL(4,2)  NOT NULL DEFAULT 0.25,
    k_late_penalty      DECIMAL(4,2)  NOT NULL DEFAULT 1.50,
    no_show_penalty     DECIMAL(10,2) NOT NULL DEFAULT 10.00,
    created_by          BIGINT        NULL,
    CONSTRAINT fk_pricing_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    CONSTRAINT fk_pricing_user FOREIGN KEY (created_by) REFERENCES user (id),
    CONSTRAINT ck_pricing_dates CHECK (valid_to IS NULL OR valid_to > valid_from),
    CONSTRAINT uq_pricing_version UNIQUE (parking_id, version)
) ENGINE=InnoDB;

CREATE TABLE scoring_profile (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    name       VARCHAR(40)  NOT NULL UNIQUE,
    w_distance DECIMAL(3,2) NOT NULL,
    w_price    DECIMAL(3,2) NOT NULL,
    w_category DECIMAL(3,2) NOT NULL,
    w_walking  DECIMAL(3,2) NOT NULL,
    is_default BOOLEAN      NOT NULL DEFAULT FALSE,
    CONSTRAINT ck_scoring_sum CHECK (w_distance + w_price + w_category + w_walking = 1.00)
) ENGINE=InnoDB;

CREATE TABLE holiday (
    id    BIGINT AUTO_INCREMENT PRIMARY KEY,
    day   DATE        NOT NULL UNIQUE,
    label VARCHAR(80) NOT NULL
) ENGINE=InnoDB;

-- ---------- IoT ----------
CREATE TABLE sensor (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    spot_id      BIGINT      NULL UNIQUE COMMENT 'Une place a au plus un capteur',
    code         VARCHAR(40) NOT NULL UNIQUE,
    status       ENUM('ONLINE','OFFLINE') NOT NULL DEFAULT 'OFFLINE',
    battery      TINYINT UNSIGNED NULL,
    last_seen_at DATETIME    NULL,
    CONSTRAINT fk_sensor_spot FOREIGN KEY (spot_id) REFERENCES parking_spot (id),
    CONSTRAINT ck_sensor_battery CHECK (battery IS NULL OR battery <= 100)
) ENGINE=InnoDB;

CREATE TABLE sensor_measurement (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    sensor_id   BIGINT   NOT NULL,
    occupied    BOOLEAN  NOT NULL,
    battery     TINYINT UNSIGNED NULL,
    measured_at DATETIME NOT NULL,
    received_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_measure_sensor FOREIGN KEY (sensor_id) REFERENCES sensor (id),
    INDEX ix_measure_date (sensor_id, measured_at)
) ENGINE=InnoDB;

CREATE TABLE spot_status_history (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    spot_id    BIGINT   NOT NULL,
    old_status ENUM('LIBRE','RESERVEE','OCCUPEE','INDISPONIBLE') NOT NULL,
    new_status ENUM('LIBRE','RESERVEE','OCCUPEE','INDISPONIBLE') NOT NULL,
    source     ENUM('RESERVATION','SENSOR','AGENT','MANAGER','SYSTEM') NOT NULL,
    reason     VARCHAR(255) NULL,
    changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_spot_history FOREIGN KEY (spot_id) REFERENCES parking_spot (id),
    INDEX ix_spot_history (spot_id, changed_at)
) ENGINE=InnoDB;

-- ---------- Réservation et accès ----------
CREATE TABLE reservation (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT        NOT NULL,
    vehicle_id       BIGINT        NOT NULL,
    spot_id          BIGINT        NOT NULL,
    pricing_rule_id  BIGINT        NOT NULL COMMENT 'Règle mémorisée : prix garanti',
    start_time       DATETIME      NOT NULL,
    end_time         DATETIME      NOT NULL,
    status           ENUM('CONFIRMEE','EN_COURS','TERMINEE','ANNULEE','EXPIREE') NOT NULL DEFAULT 'CONFIRMEE',
    guaranteed_price DECIMAL(10,2) NOT NULL,
    created_at       DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version          INT           NOT NULL DEFAULT 0,
    CONSTRAINT fk_resa_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT fk_resa_vehicle FOREIGN KEY (vehicle_id) REFERENCES vehicle (id),
    CONSTRAINT fk_resa_spot FOREIGN KEY (spot_id) REFERENCES parking_spot (id),
    CONSTRAINT fk_resa_pricing FOREIGN KEY (pricing_rule_id) REFERENCES pricing_rule (id),
    CONSTRAINT ck_resa_dates CHECK (end_time > start_time),
    INDEX ix_resa_slot (spot_id, start_time, end_time),
    INDEX ix_resa_user (user_id, start_time)
) ENGINE=InnoDB;

CREATE TABLE reservation_history (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    reservation_id BIGINT       NOT NULL,
    status         ENUM('CONFIRMEE','EN_COURS','TERMINEE','ANNULEE','EXPIREE') NOT NULL,
    author_id      BIGINT       NULL COMMENT 'NULL = système',
    reason         VARCHAR(255) NULL,
    changed_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_resa_history FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_resa_history_user FOREIGN KEY (author_id) REFERENCES user (id)
) ENGINE=InnoDB;

CREATE TABLE parking_session (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    reservation_id BIGINT        NOT NULL UNIQUE,
    entry_time     DATETIME      NOT NULL,
    exit_time      DATETIME      NULL,
    entry_agent_id BIGINT        NOT NULL,
    exit_agent_id  BIGINT        NULL,
    penalty        DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    final_amount   DECIMAL(10,2) NULL,
    CONSTRAINT fk_session_resa FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_session_entry FOREIGN KEY (entry_agent_id) REFERENCES user (id),
    CONSTRAINT fk_session_exit FOREIGN KEY (exit_agent_id) REFERENCES user (id),
    CONSTRAINT ck_session_dates CHECK (exit_time IS NULL OR exit_time >= entry_time)
) ENGINE=InnoDB;

CREATE TABLE qr_token (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    reservation_id BIGINT      NOT NULL,
    direction      ENUM('ENTRY','EXIT') NOT NULL,
    nonce          VARCHAR(64) NOT NULL UNIQUE,
    expires_at     DATETIME    NOT NULL,
    used_at        DATETIME    NULL,
    CONSTRAINT fk_qr_resa FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT uq_qr_direction UNIQUE (reservation_id, direction)
) ENGINE=InnoDB;

CREATE TABLE idempotency_key (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    key_value   VARCHAR(80) NOT NULL,
    operation   VARCHAR(40) NOT NULL,
    resource_id BIGINT      NULL,
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_idem_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT uq_idem UNIQUE (user_id, operation, key_value)
) ENGINE=InnoDB;

-- ---------- Finance ----------
CREATE TABLE subscription (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT      NOT NULL,
    plan       VARCHAR(40) NOT NULL,
    start_date DATE        NOT NULL,
    end_date   DATE        NOT NULL,
    discount   DECIMAL(4,2) NOT NULL DEFAULT 0.15,
    CONSTRAINT fk_subscription_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT ck_subscription_dates CHECK (end_date > start_date)
) ENGINE=InnoDB;

CREATE TABLE payment (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    reservation_id    BIGINT        NULL,
    subscription_id   BIGINT        NULL,
    parent_payment_id BIGINT        NULL COMMENT 'Paiement remboursé',
    type              ENUM('CHARGE','REFUND') NOT NULL DEFAULT 'CHARGE',
    status            ENUM('PENDING','SUCCEEDED','FAILED','REFUNDED') NOT NULL DEFAULT 'PENDING',
    amount            DECIMAL(10,2) NOT NULL,
    attempt           TINYINT       NOT NULL DEFAULT 1,
    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_resa FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_payment_subscription FOREIGN KEY (subscription_id) REFERENCES subscription (id),
    CONSTRAINT fk_payment_parent FOREIGN KEY (parent_payment_id) REFERENCES payment (id),
    CONSTRAINT ck_payment_target CHECK ((reservation_id IS NULL) <> (subscription_id IS NULL)),
    CONSTRAINT ck_payment_amount CHECK (amount >= 0),
    CONSTRAINT ck_payment_attempt CHECK (attempt BETWEEN 1 AND 3),
    INDEX ix_payment_date (status, created_at)
) ENGINE=InnoDB;

CREATE TABLE invoice (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    payment_id     BIGINT        NOT NULL UNIQUE,
    number         VARCHAR(20)   NOT NULL UNIQUE COMMENT 'ex. SP-2026-000123',
    parking_amount DECIMAL(10,2) NOT NULL,
    discount       DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    penalty        DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    total          DECIMAL(10,2) NOT NULL,
    issued_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_invoice_payment FOREIGN KEY (payment_id) REFERENCES payment (id),
    CONSTRAINT ck_invoice_total CHECK (total = parking_amount - discount + penalty)
) ENGINE=InnoDB;

CREATE TABLE invoice_sequence (
    year        SMALLINT PRIMARY KEY,
    last_number INT NOT NULL DEFAULT 0
) ENGINE=InnoDB;

-- ---------- Transverse ----------
CREATE TABLE notification (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NOT NULL,
    type       VARCHAR(40)  NOT NULL,
    title      VARCHAR(120) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES user (id),
    INDEX ix_notification_user (user_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE incident (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    parking_id  BIGINT       NOT NULL,
    spot_id     BIGINT       NULL,
    reported_by BIGINT       NULL COMMENT 'NULL = système',
    type        ENUM('SENSOR_OFFLINE','INCONSISTENCY','UNAUTHORIZED_ACCESS','SENSOR_ANOMALY','OTHER') NOT NULL,
    status      ENUM('OPEN','IN_PROGRESS','CLOSED') NOT NULL DEFAULT 'OPEN',
    description VARCHAR(500) NOT NULL,
    created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    closed_at   DATETIME     NULL,
    CONSTRAINT fk_incident_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    CONSTRAINT fk_incident_spot FOREIGN KEY (spot_id) REFERENCES parking_spot (id),
    CONSTRAINT fk_incident_user FOREIGN KEY (reported_by) REFERENCES user (id),
    INDEX ix_incident_status (parking_id, status)
) ENGINE=InnoDB;

CREATE TABLE audit_log (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT       NULL,
    action     VARCHAR(60)  NOT NULL,
    result     VARCHAR(20)  NOT NULL,
    ip_address VARCHAR(45)  NULL,
    device     VARCHAR(255) NULL,
    details    VARCHAR(500) NULL,
    created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (user_id) REFERENCES user (id),
    INDEX ix_audit_user (user_id, created_at)
) ENGINE=InnoDB;

-- ---------- Journaux en écriture seule ----------
CREATE TRIGGER audit_log_no_update BEFORE UPDATE ON audit_log
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log : modification interdite';
CREATE TRIGGER audit_log_no_delete BEFORE DELETE ON audit_log
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log : suppression interdite';
CREATE TRIGGER reservation_history_no_update BEFORE UPDATE ON reservation_history
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'reservation_history : modification interdite';
CREATE TRIGGER reservation_history_no_delete BEFORE DELETE ON reservation_history
    FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'reservation_history : suppression interdite';

-- ---------- Données nécessaires au fonctionnement ----------
INSERT INTO role (name) VALUES ('ADMIN'), ('MANAGER'), ('DRIVER'), ('AGENT');

INSERT INTO pricing_rule (parking_id, version, valid_from) VALUES (NULL, 1, '2026-01-01 00:00:00');

INSERT INTO scoring_profile (name, w_distance, w_price, w_category, w_walking, is_default) VALUES
    ('Équilibré', 0.35, 0.30, 0.15, 0.20, TRUE),
    ('Proche',    0.55, 0.15, 0.15, 0.15, FALSE),
    ('Économique', 0.15, 0.55, 0.15, 0.15, FALSE);
