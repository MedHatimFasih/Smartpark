# Base de données

- `install.sql` : crée la base `smartpark`, les 33 tables, la vue `v_parking_capacity` et le jeu d'essai.
- `reset.sql` : supprime toute la base.
- `migrations/` : un fichier par changement. Ne jamais modifier un fichier déjà fusionné.
- `seed/` : données de test (3 parkings, 120 places, 120 capteurs, 5 comptes).

À la main, depuis ce dossier, dans l'invite de commandes (cmd) :

```
mysql -u root -p --default-character-set=utf8mb4 < install.sql
```
