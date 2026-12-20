package ma.emsi.smartpark.contract;

import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;

/**
 * Seul endroit qui change l'état d'une place.
 * Fourni par M3 (Idriss), utilisé par M5, M7.
 */
public interface SpotStateService {

    /** Change l'état et écrit l'historique. Transition interdite : erreur 409. */
    void changeStatus(long spotId, SpotStatus target, StatusSource source, String reason);
}
