-- M2 · Gestion des parkings (Idriss)
-- Traçabilité des parkings, suppression logique des zones, date d'affectation du personnel,
-- vue de capacité calculée (capacité = nombre de places actives, jamais stockée en double).
-- Aucune donnée supprimée : ajouts de colonnes, d'index, de contraintes et d'une vue.

-- ---------- parking : qui l'a créé et quand ----------
ALTER TABLE parking
    ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER active,
    ADD COLUMN updated_at DATETIME NULL ON UPDATE CURRENT_TIMESTAMP AFTER created_at,
    ADD COLUMN created_by BIGINT   NULL COMMENT 'Administrateur qui a créé le parking' AFTER updated_at,
    ADD CONSTRAINT fk_parking_creator FOREIGN KEY (created_by) REFERENCES user (id),
    ADD INDEX ix_parking_active (active, deleted_at);

-- ---------- parking_zone : suppression logique comme parking et parking_spot ----------
ALTER TABLE parking_zone
    ADD COLUMN active     BOOLEAN  NOT NULL DEFAULT TRUE AFTER floor,
    ADD COLUMN deleted_at DATETIME NULL AFTER active,
    ADD COLUMN version    INT      NOT NULL DEFAULT 0 COMMENT 'Verrouillage optimiste' AFTER deleted_at,
    ADD CONSTRAINT ck_zone_floor CHECK (floor BETWEEN -10 AND 50);

-- ---------- parking_staff : date et auteur de l'affectation ----------
ALTER TABLE parking_staff
    ADD COLUMN assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN assigned_by BIGINT   NULL COMMENT 'Administrateur qui a fait l''affectation',
    ADD CONSTRAINT fk_staff_assigner FOREIGN KEY (assigned_by) REFERENCES user (id),
    ADD INDEX ix_staff_parking (parking_id, staff_role);

-- ---------- Capacité calculée par parking (lecture seule) ----------
-- Seules les zones et places actives et non supprimées comptent.
CREATE VIEW v_parking_capacity AS
SELECT p.id                                                         AS parking_id,
       COUNT(s.id)                                                  AS capacity,
       COALESCE(SUM(s.status = 'LIBRE'), 0)                         AS free_spots,
       COALESCE(SUM(s.status = 'RESERVEE'), 0)                      AS reserved_spots,
       COALESCE(SUM(s.status = 'OCCUPEE'), 0)                       AS occupied_spots,
       COALESCE(SUM(s.status = 'INDISPONIBLE'), 0)                  AS unavailable_spots
FROM parking p
LEFT JOIN parking_zone z ON z.parking_id = p.id AND z.active AND z.deleted_at IS NULL
LEFT JOIN parking_spot s ON s.zone_id = z.id AND s.active AND s.deleted_at IS NULL
WHERE p.deleted_at IS NULL
GROUP BY p.id;
