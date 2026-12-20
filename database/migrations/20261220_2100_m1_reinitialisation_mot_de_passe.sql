-- M1 : réinitialisation du mot de passe par lien à usage unique, valable 30 min.
CREATE TABLE password_reset (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT   NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE COMMENT 'SHA-256, jamais le jeton en clair',
    expires_at DATETIME NOT NULL,
    used_at    DATETIME NULL,
    created_at DATETIME NOT NULL,
    CONSTRAINT fk_reset_user FOREIGN KEY (user_id) REFERENCES user (id)
) ENGINE=InnoDB;
