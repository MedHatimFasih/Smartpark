-- Crée la base smartpark, les tables et le jeu d'essai.
-- À lancer depuis le dossier database :  mysql -u root -p --default-character-set=utf8mb4 < install.sql
-- Nouvelle migration : ajouter une ligne SOURCE à la fin de la partie « Migrations ».
CREATE DATABASE smartpark CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE smartpark;

-- Migrations, dans l'ordre des noms
SOURCE migrations/20261220_1600_m0_schema_initial.sql
SOURCE migrations/20261220_1710_m2_parkings_zones.sql
SOURCE migrations/20261220_1720_m3_places_incidents.sql
SOURCE migrations/20261220_1730_m4_iot.sql
SOURCE migrations/20261220_1740_m6_tarification.sql
SOURCE migrations/20261220_1750_m8_paiement.sql
SOURCE migrations/20261220_1800_m9_alertes_gestionnaire.sql
SOURCE migrations/20261220_2100_m1_reinitialisation_mot_de_passe.sql
SOURCE migrations/20261220_2200_m9_notifications_conducteur.sql
SOURCE migrations/20261220_2310_m4_mqtt.sql
SOURCE migrations/20261221_0400_m8_paiement_unique.sql

-- Jeu d'essai
SOURCE seed/01_jeu_essai.sql

SELECT COUNT(*) AS nombre_de_tables FROM information_schema.tables WHERE table_schema = 'smartpark';
