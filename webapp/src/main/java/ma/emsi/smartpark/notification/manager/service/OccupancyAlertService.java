package ma.emsi.smartpark.notification.manager.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.util.logging.Level;
import java.util.logging.Logger;
import ma.emsi.smartpark.common.enums.AlertSeverity;
import ma.emsi.smartpark.common.enums.NotificationType;
import ma.emsi.smartpark.contract.ManagerAlertService;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.OccupancySnapshot;
import ma.emsi.smartpark.notification.manager.model.AlertSetting;
import ma.emsi.smartpark.notification.manager.repository.AlertSettingRepository;

/**
 * Alerte HIGH_OCCUPANCY quand le taux d'occupation d'un parking actif dépasse son seuil (> 90 % par défaut).
 * L'anti-rafale évite de répéter l'alerte à chaque passage.
 */
@ApplicationScoped
public class OccupancyAlertService {

    private static final Logger LOG = Logger.getLogger(OccupancyAlertService.class.getName());

    @Inject
    private ParkingStructureService structure;

    @Inject
    private AlertSettingRepository settings;

    @Inject
    private ManagerAlertService alerts;

    /**
     * Un parking après l'autre. Pas de transaction englobante : chaque alerte est enregistrée dans la transaction
     * de ManagerAlertService, donc un échec sur un parking n'empêche pas les autres.
     */
    public int checkAll() {
        int sent = 0;
        for (Long parkingId : structure.activeParkingIds()) {
            try {
                sent += check(parkingId);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Contrôle d'occupation impossible pour le parking " + parkingId, e);
            }
        }
        return sent;
    }

    public int check(long parkingId) {
        OccupancySnapshot snapshot = structure.occupancy(parkingId).orElse(null);
        if (snapshot == null || snapshot.capacity() <= 0) {
            return 0;
        }
        AlertSetting setting = settings.effective(parkingId);
        BigDecimal percent = snapshot.rate().movePointRight(2).stripTrailingZeros();
        if (!setting.isNotifyHighOccupancy() || percent.compareTo(BigDecimal.valueOf(setting.getOccupancyThreshold())) <= 0) {
            return 0;
        }
        return alerts.alert(parkingId, null, NotificationType.HIGH_OCCUPANCY, AlertSeverity.WARNING,
                "Occupation élevée : " + percent.toPlainString().replace('.', ',') + " %",
                snapshot.free() + " place(s) libre(s) sur " + snapshot.capacity() + " (seuil " + setting.getOccupancyThreshold() + " %).");
    }
}
