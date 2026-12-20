# Socle commun et contrats ajoutés par Idriss

Fichiers partagés ajoutés pour M2, M3, M4, M6, M8 et M9 gestionnaire. À valider avec Ahmed (fichiers communs).

Seule modification d'un fichier existant : `contract/IncidentService.java`, méthode `reportForSensor(parkingId, spotId, sensorId, type, description)` ajoutée.

| Fichier | Rôle | Dépendances |
|---|---|---|
| `webapp/src/main/java/ma/emsi/smartpark/common/api/PageResponse.java` | Liste paginée renvoyée par l'API : page commence à 0. | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/common/api/UserRef.java` | Nom d'un utilisateur, pour l'affichage (personnel d'un parking, auteur d'un changement). Classe à getters (et non record) : lisible par l'EL des pages Faces et par JSON-B. | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/common/web/FacesMessages.java` | Affiche les résultats et les erreurs métier dans les pages Faces (p:messages / p:growl). | Faces ; module : `BusinessException` |
| `webapp/src/main/java/ma/emsi/smartpark/common/web/ParkingOption.java` | Choix d'un parking dans une liste déroulante (classe à getters pour l'EL). | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/common/web/ParkingOptions.java` | Parkings que l'utilisateur connecté peut choisir dans une page de gestion : tous pour l'administrateur, ses parkings affectés pour le gestionnaire et l'agent. Passe seulement par les contrats de M2. | CDI ; autres paquets : `contract/ParkingStructureService` ; module : `AccessGuard` |
| `webapp/src/main/java/ma/emsi/smartpark/common/security/AccessGuard.java` | Contrôle des droits dans la couche métier : rôle, puis périmètre du gestionnaire ou de l'agent. Passe seulement par le contrat UserContext (M1), jamais par les classes de M1. | CDI ; autres paquets : `contract/UserContext` ; module : `BusinessException`, `RoleName` |
| `webapp/src/main/java/ma/emsi/smartpark/common/validation/RequestValidator.java` | Applique Bean Validation aux DTO d'entrée dans les services. Les pages Faces et l'API passent ainsi par la même validation. | Bean Validation, CDI ; module : `BusinessException` |
| `webapp/src/main/java/ma/emsi/smartpark/common/persistence/EntityManagers.java` | Petites aides JPA partagées : écriture immédiate avec conflits traduits en 409, heure UTC. | JPA ; module : `BusinessException` |
| `webapp/src/main/java/ma/emsi/smartpark/common/enums/AlertSeverity.java` | Gravité d'une alerte gestionnaire. Mêmes valeurs que notification.severity dans MySQL. | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/common/error/ValidationExceptionMapper.java` | Erreurs de Bean Validation (@Valid sur l'API) : 400 au format JSON commun. | Bean Validation, JAX-RS |
| `webapp/src/main/java/ma/emsi/smartpark/contract/ParkingStructureService.java` | Structure des parkings : zones, personnel, occupation. Fourni par M2 (Idriss), utilisé par M3, M4, M6, M9 gestionnaire, M10. | module : `OccupancySnapshot`, `ParkingSummary`, `ZoneSummary` |
| `webapp/src/main/java/ma/emsi/smartpark/contract/SpotQueryService.java` | Lecture des places. Fourni par M3 (Idriss), utilisé par M2, M4, M5, M7, M8. | autres paquets : `common/SpotCategory` ; module : `SpotSummary` |
| `webapp/src/main/java/ma/emsi/smartpark/contract/SpotCommandService.java` | Création et modification des places (pas de leur état : voir SpotStateService). Fourni par M3 (Idriss), utilisé par M2 (page de détail d'un parking). Les droits (administrateur, gestionnaire du parking) sont vérifiés par M3. | autres paquets : `common/SpotCategory` |
| `webapp/src/main/java/ma/emsi/smartpark/contract/ManagerAlertService.java` | Alertes envoyées aux gestionnaires d'un parking. Fourni par M9 gestionnaire (Idriss), utilisé par M3, M4, M7. | autres paquets : `common/AlertSeverity`, `common/NotificationType` |
| `webapp/src/main/java/ma/emsi/smartpark/contract/SubscriptionQueryService.java` | Abonnements des conducteurs. Fourni par M8 (Idriss), utilisé par M6 (réduction abonné). | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/contract/dto/OccupancySnapshot.java` | Compteurs de places actives d'un parking, à un instant donné. | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/contract/dto/SpotSummary.java` | Place vue par les autres modules. | autres paquets : `common/SpotCategory`, `common/SpotStatus` |
| `webapp/src/main/java/ma/emsi/smartpark/contract/dto/ZoneSummary.java` | Zone vue par les autres modules. | JDK seulement |
| `webapp/src/main/java/ma/emsi/smartpark/contract/event/SpotStatusChanged.java` | Événement CDI émis par M3 après chaque changement d'état d'une place. Observé par M4 (diffusion WebSocket) et par qui en a besoin, sans dépendre de M3. | autres paquets : `common/SpotStatus`, `common/StatusSource` |
