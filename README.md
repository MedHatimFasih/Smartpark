# SmartPark

Application web de gestion et de supervision de parkings connectés.
Java 17 · Jakarta EE 10 · Payara 6 · MySQL 8 · MQTT · IntelliJ IDEA

Équipe : Ahmed Hatim Fasih et Idriss Benfanich · Projet académique 2026-2027

## Démarrer (Windows)

1. **Outils** : lancer `scripts/1-installer-outils.bat` (JDK 17, Git, Mosquitto). MySQL 8 et IntelliJ doivent être installés.
2. **Base de données** : lancer `scripts/2-installer-base.bat` et taper son mot de passe MySQL.
3. **Configuration** : copier `config/local.properties.example` en `config/local.properties`, puis y mettre son mot de passe MySQL.
4. **IntelliJ** : `File > Open`, choisir le dossier `smartpark`, accepter l'import Maven. Vérifier le JDK 17 dans `File > Project Structure`.
5. **Lancer** : choisir la configuration **SmartPark - lancer**, puis Run. Le premier lancement télécharge Payara et peut être long.
6. **Vérifier** : ouvrir https://localhost:8181/smartpark/ (l'ancienne adresse http://localhost:8080/smartpark/ y renvoie). Le navigateur affiche un avertissement, car le certificat est celui de démonstration de Payara : choisir « Paramètres avancés », puis « Continuer ». La page doit afficher « Base de données : connectée ».

API : https://localhost:8181/smartpark/api/health doit répondre 200.

Documentation Swagger de l'API : https://localhost:8181/smartpark/api-docs.html . Elle lit `webapp/src/main/webapp/openapi.json`, à mettre à jour quand l'API change (`OpenApiTest` échoue sinon).

En ligne de commande, la même chose avec Maven : `mvn -pl webapp package cargo:run`. Arrêt : `Ctrl+C`.

**Depuis un téléphone** (caméra du scan) : même Wi-Fi que le PC, puis `https://ADRESSE-IP-DU-PC:8181/smartpark/` (`ipconfig` donne l'adresse). Si la page ne s'ouvre pas, autoriser le port 8181 dans le pare-feu Windows. Pour une mise en ligne, remplacer le certificat de démonstration par un vrai certificat.

Si vous modifiez le mot de passe MySQL, relancez : il est lu au moment de créer le WAR.
Un mot de passe qui contient `&` ou `<` doit être écrit `&amp;` ou `&lt;` dans `local.properties`.

## GitHub Actions

À chaque push sur `main` et chaque Pull Request (`.github/workflows/ci.yml`) :

1. **Compilation et tests JUnit**, puis recherche de mots de passe dans Git et de failles connues dans les bibliothèques (base OSV).
2. **Déploiement sur Payara et tests de sécurité** : base MySQL neuve, application démarrée, puis `scripts/tests-securite.py`
   (accès sans jeton, rôles, injection SQL, XSS, CSRF, HTTPS, force brute). Après un push, le WAR vérifié se télécharge en bas de la page de l'exécution.

## Comptes de test

| E-mail | Rôle |
| --- | --- |
| admin@smartpark.test | Administrateur |
| manager@smartpark.test | Gestionnaire |
| driver@smartpark.test | Conducteur |
| agent@smartpark.test | Agent |

Mot de passe de tous ces comptes : `Test1234!` (développement seulement).

## Dossiers

| Dossier | Contenu |
| --- | --- |
| `webapp/` | Application Jakarta EE : pages, API, services, entités |
| `iot-simulator/` | Simulateur de capteurs MQTT |
| `database/` | `install.sql`, `migrations/`, `seed/` |
| `config/` | Connexion MySQL de chaque PC |
| `scripts/` | Installation sous Windows ; tests de sécurité et contrôle des bibliothèques (Python) |
| `infra/` | Configuration de Mosquitto |
| `documentation/` | Cahier des charges, rapport, manuel utilisateur, cahier de recette, fiches des modules |
| `diagrams/` | UML |
| `postman/` | Tests de l'API : importer les deux fichiers dans Postman, choisir l'environnement « SmartPark local » et désactiver « SSL certificate verification » (certificat de démonstration) |

Dans `webapp/src/main/java/ma/emsi/smartpark/` : `common/` (socle), `contract/` (interfaces entre modules), puis un package par module.
Chaque module contient `web`, `api`, `service`, `model`, `repository`.

| Module | Package | Responsable |
| --- | --- | --- |
| M1 | auth | Ahmed |
| M2 | parking | Idriss |
| M3 | spot | Idriss |
| M4 | iot | Idriss |
| M5 | reservation | Ahmed |
| M6 | pricing | Idriss |
| M7 | access | Ahmed |
| M8 | payment | Idriss |
| M9 | notification/driver · notification/manager | Ahmed · Idriss |
| M10 | dashboard | Ahmed |

## Règles à retenir

- Chacun modifie seulement les fichiers de ses modules : package, pages, `mXX.css`, `mXX.properties`, `menu/mXX.xhtml`.
- Un module appelle un autre module par `contract/`, jamais par ses classes internes.
- Nouvelle entité : il suffit d'ajouter la classe avec `@Entity`. Rien à changer dans `persistence.xml`.
- Nouveau changement de base : créer `database/migrations/AAAAMMJJ_HHMM_mX_sujet.sql`, puis ajouter sa ligne `SOURCE` dans `install.sql`.
- Leaflet et html5-qrcode sont dans `webapp/src/main/webapp/resources/vendor/`. Les appeler avec
  `#{request.contextPath}/resources/vendor/leaflet/leaflet.css` pour garder les icônes.
- Méthode Git complète : `documentation/git.md`.
