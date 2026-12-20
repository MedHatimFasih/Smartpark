-- M9 (conducteur) : préférences, parkings favoris et rappels déjà envoyés.

-- Types de notification que l'utilisateur ne veut plus recevoir (aucune ligne = tout est reçu)
CREATE TABLE notification_mute (
    id      BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT      NOT NULL,
    type    VARCHAR(40) NOT NULL,
    CONSTRAINT fk_mute_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT uq_mute UNIQUE (user_id, type)
) ENGINE=InnoDB;

-- Parkings suivis par un conducteur : alerte quand une place se libère après un parking complet
CREATE TABLE favorite_parking (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT   NOT NULL,
    parking_id BIGINT   NOT NULL,
    was_full   BOOLEAN  NOT NULL DEFAULT FALSE COMMENT 'Complet au dernier contrôle',
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_favorite_user FOREIGN KEY (user_id) REFERENCES user (id),
    CONSTRAINT fk_favorite_parking FOREIGN KEY (parking_id) REFERENCES parking (id),
    CONSTRAINT uq_favorite UNIQUE (user_id, parking_id),
    INDEX ix_favorite_parking (parking_id)
) ENGINE=InnoDB;

-- Un seul rappel d'expiration par réservation, même après un redémarrage
CREATE TABLE reservation_reminder (
    reservation_id BIGINT   PRIMARY KEY,
    sent_at        DATETIME NOT NULL,
    CONSTRAINT fk_reminder_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id)
) ENGINE=InnoDB;
