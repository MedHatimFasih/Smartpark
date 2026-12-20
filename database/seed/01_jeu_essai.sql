-- Jeu d'essai : personnes, plaques et parkings inventés. Développement seulement.
-- Mot de passe de tous les comptes de test : Test1234!
SET @h = '$2a$12$zlHATXZoSFRQPQZGWe7z..X1x4QFW9Qn4s0/vDZyT4nM8dOu..nnK';

INSERT INTO user (role_id, email, password_hash, full_name)
SELECT r.id, x.email, @h, x.full_name
FROM (
    SELECT 'ADMIN' AS role_name, 'admin@smartpark.test' AS email, 'Admin Test' AS full_name
    UNION ALL SELECT 'MANAGER', 'manager@smartpark.test', 'Gestionnaire Test'
    UNION ALL SELECT 'AGENT', 'agent@smartpark.test', 'Agent Test'
    UNION ALL SELECT 'DRIVER', 'driver@smartpark.test', 'Conducteur Test'
    UNION ALL SELECT 'DRIVER', 'driver2@smartpark.test', 'Conducteur Test 2'
) x JOIN role r ON r.name = x.role_name;

SET @manager = (SELECT id FROM user WHERE email = 'manager@smartpark.test');
SET @agent   = (SELECT id FROM user WHERE email = 'agent@smartpark.test');
SET @driver  = (SELECT id FROM user WHERE email = 'driver@smartpark.test');
SET @driver2 = (SELECT id FROM user WHERE email = 'driver2@smartpark.test');

INSERT INTO vehicle (user_id, plate, category, brand) VALUES
    (@driver,  'TEST-0001', 'STANDARD',   'Voiture de test'),
    (@driver,  'TEST-0002', 'ELECTRIQUE', 'Voiture électrique de test'),
    (@driver2, 'TEST-0003', 'MOTO',       'Moto de test');

SET @hours = '{"MON":["07:00","23:00"],"TUE":["07:00","23:00"],"WED":["07:00","23:00"],"THU":["07:00","23:00"],"FRI":["07:00","23:00"],"SAT":["08:00","23:00"],"SUN":["08:00","22:00"]}';

INSERT INTO parking (name, address, latitude, longitude, opening_hours) VALUES
    ('Parking Démo Centre', 'Centre-ville, Marrakech',  31.634700, -8.010500, @hours),
    ('Parking Démo Gare',   'Quartier gare, Marrakech', 31.630500, -8.017000, @hours),
    ('Parking Démo Nord',   'Quartier nord, Marrakech', 31.648500, -8.012000, @hours);

-- Le gestionnaire et l'agent s'occupent des deux premiers parkings
INSERT INTO parking_staff (user_id, parking_id, staff_role)
SELECT @manager, id, 'MANAGER' FROM parking WHERE name IN ('Parking Démo Centre', 'Parking Démo Gare')
UNION ALL
SELECT @agent, id, 'AGENT' FROM parking WHERE name IN ('Parking Démo Centre', 'Parking Démo Gare');

INSERT INTO parking_zone (parking_id, code, label, floor)
SELECT p.id, z.code, z.label, z.floor
FROM parking p
CROSS JOIN (SELECT 'A' AS code, 'Rez-de-chaussée - Zone A' AS label, 0 AS floor
            UNION ALL SELECT 'B', 'Niveau -1 - Zone B', -1) z;

-- 20 places par zone : 2 PMR, 2 électriques, 2 motos, 14 standard
INSERT INTO parking_spot (zone_id, number, category, walking_meters)
WITH RECURSIVE n (i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 20)
SELECT z.id,
       CONCAT(z.code, LPAD(n.i, 2, '0')),
       CASE WHEN n.i <= 2 THEN 'PMR' WHEN n.i <= 4 THEN 'ELECTRIQUE' WHEN n.i >= 19 THEN 'MOTO' ELSE 'STANDARD' END,
       n.i * 5 + ABS(z.floor) * 30
FROM parking_zone z CROSS JOIN n;

-- Un capteur par place
INSERT INTO sensor (spot_id, code)
SELECT s.id, CONCAT('CAP-', LPAD(s.id, 4, '0')) FROM parking_spot s;

-- Jours fériés marocains à date fixe. Les fêtes religieuses sont à saisir par l'administrateur.
INSERT INTO holiday (day, label) VALUES
    ('2027-01-01', 'Nouvel An'),
    ('2027-01-11', 'Manifeste de l''Indépendance'),
    ('2027-01-14', 'Nouvel An amazigh'),
    ('2027-05-01', 'Fête du Travail'),
    ('2027-07-30', 'Fête du Trône'),
    ('2027-08-14', 'Oued Ed-Dahab'),
    ('2027-08-20', 'Révolution du Roi et du Peuple'),
    ('2027-08-21', 'Fête de la Jeunesse'),
    ('2027-11-06', 'Marche Verte'),
    ('2027-11-18', 'Fête de l''Indépendance');

-- Une réservation terminée : exemple du cahier des charges (30,60 + 6,00 = 36,60 DH)
SET @spot = (SELECT s.id FROM parking_spot s JOIN parking_zone z ON z.id = s.zone_id JOIN parking p ON p.id = z.parking_id
             WHERE p.name = 'Parking Démo Centre' AND s.number = 'A05');
SET @vehicle = (SELECT id FROM vehicle WHERE plate = 'TEST-0001');
SET @rule = (SELECT id FROM pricing_rule WHERE parking_id IS NULL AND version = 1);

INSERT INTO subscription (user_id, plan, start_date, end_date) VALUES (@driver, 'MENSUEL', '2026-12-01', '2026-12-31');

INSERT INTO reservation (user_id, vehicle_id, spot_id, pricing_rule_id, start_time, end_time, status, guaranteed_price)
VALUES (@driver, @vehicle, @spot, @rule, '2026-12-15 17:30:00', '2026-12-15 20:30:00', 'TERMINEE', 30.60);
SET @resa = LAST_INSERT_ID();

INSERT INTO reservation_history (reservation_id, status, author_id, reason, changed_at) VALUES
    (@resa, 'CONFIRMEE', @driver, NULL, '2026-12-15 10:00:00'),
    (@resa, 'EN_COURS',  @agent,  NULL, '2026-12-15 17:35:00'),
    (@resa, 'TERMINEE',  @agent,  'Sortie avec 20 min de dépassement', '2026-12-15 20:50:00');

INSERT INTO parking_session (reservation_id, entry_time, exit_time, entry_agent_id, exit_agent_id, penalty, final_amount)
VALUES (@resa, '2026-12-15 17:35:00', '2026-12-15 20:50:00', @agent, @agent, 6.00, 36.60);

INSERT INTO payment (reservation_id, type, status, amount, created_at)
VALUES (@resa, 'CHARGE', 'SUCCEEDED', 36.60, '2026-12-15 20:51:00');
SET @payment = LAST_INSERT_ID();

INSERT INTO invoice (payment_id, number, parking_amount, discount, penalty, total, issued_at)
VALUES (@payment, 'SP-2026-000001', 36.00, 5.40, 6.00, 36.60, '2026-12-15 20:51:00');
INSERT INTO invoice_sequence (year, last_number) VALUES (2026, 1);
