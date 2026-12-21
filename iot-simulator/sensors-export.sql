-- Liste des capteurs associés à une place, pour le simulateur (format de sensors.csv).
-- Le simulateur n'accède jamais à MySQL : on exporte la liste une fois, après chaque changement d'association.
-- Depuis le dossier Smartpark :
--   mysql -u root -p smartpark --batch --skip-column-names < iot-simulator/sensors-export.sql > iot-simulator/sensors.csv
SELECT CONCAT(s.code, ';', z.parking_id, ';', s.spot_id)
FROM sensor s
JOIN parking_spot p ON p.id = s.spot_id
JOIN parking_zone z ON z.id = p.zone_id
WHERE p.active = TRUE
ORDER BY z.parking_id, s.spot_id;
