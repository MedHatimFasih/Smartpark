package ma.emsi.smartpark.spot.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import org.junit.jupiter.api.Test;

/** Machine à états des places (cahier des charges, M3). */
class SpotTransitionsTest {

    @Test
    void normalCycle() {
        assertTrue(SpotTransitions.isAllowed(SpotStatus.LIBRE, SpotStatus.RESERVEE, StatusSource.RESERVATION));
        assertTrue(SpotTransitions.isAllowed(SpotStatus.RESERVEE, SpotStatus.OCCUPEE, StatusSource.AGENT));
        assertTrue(SpotTransitions.isAllowed(SpotStatus.OCCUPEE, SpotStatus.LIBRE, StatusSource.SYSTEM));
        assertTrue(SpotTransitions.isAllowed(SpotStatus.RESERVEE, SpotStatus.LIBRE, StatusSource.RESERVATION));
    }

    @Test
    void maintenanceIsManagerOnly() {
        assertTrue(SpotTransitions.isAllowed(SpotStatus.LIBRE, SpotStatus.INDISPONIBLE, StatusSource.MANAGER));
        assertFalse(SpotTransitions.isAllowed(SpotStatus.LIBRE, SpotStatus.INDISPONIBLE, StatusSource.AGENT));
        assertTrue(SpotTransitions.isAllowed(SpotStatus.INDISPONIBLE, SpotStatus.LIBRE, StatusSource.MANAGER));
        assertFalse(SpotTransitions.isAllowed(SpotStatus.OCCUPEE, SpotStatus.INDISPONIBLE, StatusSource.MANAGER));
    }

    @Test
    void forbiddenTransitions() {
        assertFalse(SpotTransitions.isAllowed(SpotStatus.LIBRE, SpotStatus.OCCUPEE, StatusSource.AGENT));
        assertFalse(SpotTransitions.isAllowed(SpotStatus.LIBRE, SpotStatus.LIBRE, StatusSource.MANAGER));
        assertFalse(SpotTransitions.isAllowed(SpotStatus.INDISPONIBLE, SpotStatus.RESERVEE, StatusSource.RESERVATION));
    }

    @Test
    void sensorNeverForcesAState() {
        for (SpotStatus from : SpotStatus.values()) {
            for (SpotStatus to : SpotStatus.values()) {
                assertFalse(SpotTransitions.isAllowed(from, to, StatusSource.SENSOR), from + " -> " + to);
            }
        }
    }
}
