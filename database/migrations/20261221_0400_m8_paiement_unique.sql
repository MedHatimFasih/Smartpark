-- M8 · Un seul débit réussi par réservation et par motif (Idriss)
-- Filet de sécurité en base, en plus du verrou posé par PaymentProcessor. Aucune donnée supprimée.
-- Avant de lancer : cette requête ne doit rien renvoyer, sinon l'index est refusé.
--   SELECT reservation_id, purpose, COUNT(*) FROM payment
--   WHERE type = 'CHARGE' AND status IN ('SUCCEEDED','REFUNDED') AND reservation_id IS NOT NULL
--   GROUP BY reservation_id, purpose HAVING COUNT(*) > 1;
ALTER TABLE payment
    ADD COLUMN settled_key VARCHAR(40) AS (CASE WHEN type = 'CHARGE' AND status IN ('SUCCEEDED','REFUNDED')
                                                 AND reservation_id IS NOT NULL
                                                THEN CONCAT(reservation_id, '-', purpose) END) STORED
                           COMMENT 'NULL si non réglé : plusieurs échecs restent possibles',
    ADD CONSTRAINT uq_payment_settled UNIQUE (settled_key);
