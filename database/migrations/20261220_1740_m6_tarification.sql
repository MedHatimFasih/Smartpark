-- M6 · Tarification dynamique (Idriss)
-- Traçabilité des versions de règles, unicité réelle des versions globales,
-- bornes des tarifs et coefficients, auteur des jours fériés. Aucune donnée supprimée.

-- ---------- pricing_rule ----------
-- uq_pricing_version (parking_id, version) laisse passer deux règles globales de même version,
-- car MySQL considère deux NULL comme différents. scope_id (0 = global) corrige ce trou.
ALTER TABLE pricing_rule
    ADD COLUMN label      VARCHAR(120) NULL COMMENT 'Motif de la nouvelle version' AFTER version,
    ADD COLUMN created_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER created_by,
    ADD COLUMN scope_id   BIGINT AS (COALESCE(parking_id, 0)) STORED COMMENT '0 = règle globale',
    ADD CONSTRAINT uq_pricing_scope_version UNIQUE (scope_id, version),
    ADD INDEX ix_pricing_validity (scope_id, valid_from, valid_to),
    ADD CONSTRAINT ck_pricing_version CHECK (version >= 1),
    ADD CONSTRAINT ck_pricing_rates CHECK (rate_standard > 0 AND rate_pmr > 0 AND rate_electrique > 0 AND rate_moto > 0),
    ADD CONSTRAINT ck_pricing_k_occupancy CHECK (k_occupancy_low > 0 AND k_occupancy_normal > 0
                                                 AND k_occupancy_high > 0 AND k_occupancy_full > 0),
    ADD CONSTRAINT ck_pricing_k_time CHECK (k_hour_off_peak > 0 AND k_hour_peak > 0 AND k_sunday_holiday > 0),
    ADD CONSTRAINT ck_pricing_discounts CHECK (discount_subscriber BETWEEN 0 AND 1 AND discount_long_stay BETWEEN 0 AND 1
                                               AND discount_max BETWEEN 0 AND 1),
    ADD CONSTRAINT ck_pricing_penalties CHECK (k_late_penalty >= 1 AND no_show_penalty >= 0);

-- ---------- holiday : qui a saisi le jour férié ----------
ALTER TABLE holiday
    ADD COLUMN created_by BIGINT   NULL COMMENT 'Administrateur',
    ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT fk_holiday_user FOREIGN KEY (created_by) REFERENCES user (id);
