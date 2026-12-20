package ma.emsi.smartpark.common.web;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.util.List;
import ma.emsi.smartpark.common.security.AccessGuard;
import ma.emsi.smartpark.contract.ParkingStructureService;

/**
 * Parkings que l'utilisateur connecté peut choisir dans une page de gestion :
 * tous pour l'administrateur, ses parkings affectés pour le gestionnaire et l'agent.
 * Passe seulement par les contrats de M2.
 */
@ApplicationScoped
public class ParkingOptions {

    @Inject
    private ParkingStructureService structure;

    @Inject
    private AccessGuard guard;

    public List<ParkingOption> forCurrentUser() {
        return structure.allParkings().stream()
                .filter(p -> guard.canAccessParking(p.id()))
                .map(p -> new ParkingOption(p.id(), p.name()))
                .toList();
    }
}
