-- M8 · Paiement et facturation (Idriss)
-- Détails du paiement simulé (motif, référence, carte masquée, échec, remboursement),
-- cohérence des remboursements, statut des abonnements. Aucune donnée supprimée.

-- ---------- payment ----------
ALTER TABLE payment
    ADD COLUMN purpose         ENUM('RESERVATION','EXIT','NO_SHOW','SUBSCRIPTION') NOT NULL DEFAULT 'RESERVATION'
                               COMMENT 'RESERVATION = paiement à la réservation, EXIT = solde à la sortie' AFTER type,
    ADD COLUMN transaction_ref VARCHAR(64)  NULL COMMENT 'Référence renvoyée par SimulatedPaymentGateway' AFTER attempt,
    ADD COLUMN card_last4      CHAR(4)      NULL COMMENT 'Jamais le numéro complet' AFTER transaction_ref,
    ADD COLUMN failure_reason  VARCHAR(255) NULL AFTER card_last4,
    ADD COLUMN reason          VARCHAR(255) NULL COMMENT 'Motif du remboursement' AFTER failure_reason,
    ADD COLUMN created_by      BIGINT       NULL COMMENT 'Admin ou gestionnaire qui rembourse ; NULL = conducteur ou système' AFTER reason,
    ADD COLUMN processed_at    DATETIME     NULL COMMENT 'Fin du traitement (succès ou échec)' AFTER created_at,
    ADD CONSTRAINT uq_payment_transaction UNIQUE (transaction_ref),
    ADD CONSTRAINT fk_payment_creator FOREIGN KEY (created_by) REFERENCES user (id),
    ADD CONSTRAINT ck_payment_card CHECK (card_last4 IS NULL OR card_last4 REGEXP '^[0-9]{4}$'),
    ADD CONSTRAINT ck_payment_processed CHECK (processed_at IS NULL OR processed_at >= created_at);

-- Les paiements d'abonnement déjà présents prennent le bon motif
UPDATE payment SET purpose = 'SUBSCRIPTION' WHERE subscription_id IS NOT NULL;

-- Motif cohérent avec la cible, et un remboursement pointe toujours vers le paiement remboursé
ALTER TABLE payment
    ADD CONSTRAINT ck_payment_purpose CHECK ((purpose = 'SUBSCRIPTION') = (subscription_id IS NOT NULL)),
    ADD CONSTRAINT ck_payment_refund CHECK ((type = 'REFUND') = (parent_payment_id IS NOT NULL));

-- ---------- invoice : montants positifs ----------
ALTER TABLE invoice
    ADD CONSTRAINT ck_invoice_amounts CHECK (parking_amount >= 0 AND discount >= 0 AND penalty >= 0 AND total >= 0);

-- ---------- subscription : statut, date de souscription, bornes de la remise ----------
ALTER TABLE subscription
    ADD COLUMN status     ENUM('ACTIVE','CANCELLED','EXPIRED') NOT NULL DEFAULT 'ACTIVE' AFTER discount,
    ADD COLUMN created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP AFTER status,
    ADD CONSTRAINT ck_subscription_discount CHECK (discount BETWEEN 0 AND 1),
    -- « Le conducteur est-il abonné à cette date ? » (réduction M6)
    ADD INDEX ix_subscription_active (user_id, status, start_date, end_date);

UPDATE subscription SET status = 'EXPIRED' WHERE end_date < UTC_DATE() AND status = 'ACTIVE';
