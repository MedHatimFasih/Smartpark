package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.SpotCategory;

/**
 * Création et modification des places (pas de leur état : voir SpotStateService).
 * Fourni par M3 (Idriss), utilisé par M2 (page de détail d'un parking).
 * Les droits (administrateur, gestionnaire du parking) sont vérifiés par M3.
 */
public interface SpotCommandService {

    /** Crée une place LIBRE dans la zone. Numéro unique dans la zone, sinon 409. */
    long create(long zoneId, String number, SpotCategory category, int walkingMeters);

    /** Modifie numéro, catégorie et distance à pied. version : contrôle optimiste (null = sans contrôle). */
    void update(long spotId, String number, SpotCategory category, int walkingMeters, Integer version);

    /** Désactive une place LIBRE ou INDISPONIBLE (suppression logique). Refusé pour la dernière place active de la zone. */
    void deactivate(long spotId);

    /** Crée count places numérotées prefix01, prefix02... en sautant les numéros déjà pris. Renvoie le nombre créé. */
    int generate(long zoneId, String prefix, int count, SpotCategory category);

    /** Désactive toutes les places d'une zone qu'on supprime. 409 si une place est RESERVEE ou OCCUPEE. */
    void deactivateAllInZone(long zoneId);
}
