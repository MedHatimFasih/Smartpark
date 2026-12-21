# Diagrammes UML

Fichiers PlantUML (`.puml`), faits à partir du code. Les images sont dans `images/`.

| Diagramme | Source | Image |
| --- | --- | --- |
| Cas d'utilisation : visiteur, conducteur, agent | [01a](01a-cas-utilisation-conducteur-agent.puml) | [voir](images/01a-cas-utilisation-conducteur-agent.png) |
| Cas d'utilisation : gestionnaire, administrateur | [01b](01b-cas-utilisation-gestion.puml) | [voir](images/01b-cas-utilisation-gestion.png) |
| Classes : entités métier | [02](02-classes-entites.puml) | [voir](images/02-classes-entites.png) |
| Classes : services, contrats, DTO | [03](03-classes-services.puml) | [voir](images/03-classes-services.png) |
| Séquence : réserver une place | [04](04-sequence-reservation.puml) | [voir](images/04-sequence-reservation.png) |
| Séquence : valider un QR Code | [05](05-sequence-validation-qr.puml) | [voir](images/05-sequence-validation-qr.png) |
| Activités : parcours du conducteur | [06](06-activite-conducteur.puml) | [voir](images/06-activite-conducteur.png) |
| États d'une place | [07](07-etats-place.puml) | [voir](images/07-etats-place.png) |
| Composants | [08](08-composants.puml) | [voir](images/08-composants.png) |
| Déploiement | [09](09-deploiement.puml) | [voir](images/09-deploiement.png) |

Le diagramme des entités montre les tables principales. Les tables techniques (jetons, clés d'idempotence, préférences...) sont dans `database/migrations/`.

Après une modification, refaire les images depuis ce dossier avec `plantuml.jar` (https://plantuml.com/fr/download) :

    java -jar plantuml.jar -charset UTF-8 -tpng -o images *.puml
