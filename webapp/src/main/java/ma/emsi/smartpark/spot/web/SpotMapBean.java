package ma.emsi.smartpark.spot.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.enums.StatusSource;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.spot.model.Spot;
import ma.emsi.smartpark.spot.model.SpotStatusHistory;
import ma.emsi.smartpark.spot.service.SpotService;
import ma.emsi.smartpark.spot.service.dto.ReasonRequest;

/**
 * Contrôleur de manager/spots.xhtml : plan des places en grille colorée, filtres, historique et maintenance.
 * La page se met à jour en direct par le WebSocket /ws/parkings/{parkingId} (M4).
 */
@Named
@ViewScoped
public class SpotMapBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private SpotService spotService;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    private Long parkingId;
    private List<ZoneOption> zones = List.of();
    private Long zoneId;
    private String statusFilter = "";
    private String categoryFilter = "";
    private List<SpotView> allSpots = List.of();
    private SpotView selected;
    private List<HistoryRow> history = List.of();
    private String reason;
    /** Parking dont les zones et places sont chargées (le paramètre ?parking= arrive après @PostConstruct). */
    private Long loadedFor;

    @PostConstruct
    public void init() {
        try {
            parkings = parkingOptions.forCurrentUser();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Charge les données si le parking choisi a changé (liste déroulante ou ?parking={id}). */
    private void ensureLoaded() {
        if (!java.util.Objects.equals(loadedFor, parkingId)) {
            changeParking();
        }
    }

    public void changeParking() {
        loadedFor = parkingId;
        zoneId = null;
        selected = null;
        history = List.of();
        if (parkingId == null) {
            zones = List.of();
            allSpots = List.of();
            return;
        }
        try {
            List<ZoneSummary> list = spotService.zones(parkingId);
            zones = list.stream().map(ZoneOption::new).toList();
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Recharge les places (après un filtre ou un message WebSocket). */
    public void refresh() {
        if (parkingId == null) {
            return;
        }
        try {
            Map<Long, ZoneOption> byId = zones.stream().collect(Collectors.toMap(ZoneOption::getId, z -> z));
            allSpots = spotService.list(parkingId, null, null, null).stream()
                    .map(s -> new SpotView(s, byId.get(s.getZoneId()))).toList();
            if (selected != null) {
                long id = selected.getId();
                selected = allSpots.stream().filter(s -> s.getId() == id).findFirst().orElse(null);
            }
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Nombre de places du parking dans cet état (toutes zones). */
    public long count(String status) {
        ensureLoaded();
        return allSpots.stream().filter(s -> s.getStatus().name().equals(status)).count();
    }

    /** Taux d'occupation en % : (OCCUPEE + RESERVEE) / places actives. */
    public BigDecimal getOccupancyRate() {
        ensureLoaded();
        if (allSpots.isEmpty()) {
            return BigDecimal.ZERO;
        }
        long used = count("OCCUPEE") + count("RESERVEE");
        return BigDecimal.valueOf(used * 100).divide(BigDecimal.valueOf(allSpots.size()), 1, RoundingMode.HALF_UP);
    }

    public void select(SpotView spot) {
        selected = spot;
        reason = null;
        loadHistory();
    }

    public void startMaintenance() {
        maintenance(true);
    }

    public void endMaintenance() {
        maintenance(false);
    }

    private void maintenance(boolean start) {
        if (selected == null) {
            return;
        }
        try {
            ReasonRequest request = new ReasonRequest(reason);
            if (start) {
                spotService.startMaintenance(selected.getId(), request);
                FacesMessages.info("Place " + selected.getNumber() + " mise en maintenance");
            } else {
                spotService.endMaintenance(selected.getId(), request);
                FacesMessages.info("Place " + selected.getNumber() + " remise en service");
            }
            reason = null;
            refresh();
            loadHistory();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private void loadHistory() {
        if (selected == null) {
            history = List.of();
            return;
        }
        try {
            List<SpotStatusHistory> lines = spotService.history(selected.getId(), 50);
            Map<Long, UserRef> users = spotService.users(lines.stream().map(SpotStatusHistory::getChangedBy).toList());
            history = lines.stream().map(h -> new HistoryRow(h, users.get(h.getChangedBy()))).toList();
        } catch (BusinessException e) {
            history = List.of();
            FacesMessages.error(e);
        }
    }

    public SpotStatus[] getStatuses() {
        return SpotStatus.values();
    }

    public SpotCategory[] getCategories() {
        return SpotCategory.values();
    }

    public List<ParkingOption> getParkings() {
        return parkings;
    }

    public Long getParkingId() {
        return parkingId;
    }

    public void setParkingId(Long parkingId) {
        this.parkingId = parkingId;
    }

    public List<ZoneOption> getZones() {
        ensureLoaded();
        return zones;
    }

    public Long getZoneId() {
        return zoneId;
    }

    public void setZoneId(Long zoneId) {
        this.zoneId = zoneId;
    }

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public String getCategoryFilter() {
        return categoryFilter;
    }

    public void setCategoryFilter(String categoryFilter) {
        this.categoryFilter = categoryFilter;
    }

    /** Places filtrées à la volée (zone, état, catégorie changent en Ajax sans action). */
    public List<SpotView> getSpots() {
        ensureLoaded();
        return allSpots.stream()
                .filter(s -> zoneId == null || s.getZoneId() == zoneId)
                .filter(s -> statusFilter == null || statusFilter.isEmpty() || s.getStatus().name().equals(statusFilter))
                .filter(s -> categoryFilter == null || categoryFilter.isEmpty() || s.getCategory().name().equals(categoryFilter))
                .toList();
    }

    public SpotView getSelected() {
        return selected;
    }

    public List<HistoryRow> getHistory() {
        return history;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    /** Zone dans le filtre. */
    public static class ZoneOption implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final String code;
        private final String label;
        private final int floor;

        ZoneOption(ZoneSummary z) {
            this.id = z.id();
            this.code = z.code();
            this.label = z.label();
            this.floor = z.floor();
        }

        public int getFloor() {
            return floor;
        }

        public long getId() {
            return id;
        }

        public String getCode() {
            return code;
        }

        public String getLabel() {
            return label;
        }
    }

    /** Case de la grille. */
    public static class SpotView implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final long zoneId;
        private final ZoneOption zone;
        private final String number;
        private final SpotCategory category;
        private final SpotStatus status;
        private final int walkingMeters;

        SpotView(Spot s, ZoneOption zone) {
            this.id = s.getId();
            this.zoneId = s.getZoneId();
            this.zone = zone;
            this.number = s.getNumber();
            this.category = s.getCategory();
            this.status = s.getStatus();
            this.walkingMeters = s.getWalkingMeters();
        }

        public long getId() {
            return id;
        }

        public long getZoneId() {
            return zoneId;
        }

        /** zone.id, zone.code, zone.label, zone.floor. */
        public ZoneOption getZone() {
            return zone;
        }

        public String getNumber() {
            return number;
        }

        public SpotCategory getCategory() {
            return category;
        }

        public SpotStatus getStatus() {
            return status;
        }

        public int getWalkingMeters() {
            return walkingMeters;
        }
    }

    /** Ligne d'historique : changedBy.fullName (null = système ou capteur). */
    public static class HistoryRow implements Serializable {

        private static final long serialVersionUID = 1L;

        private final SpotStatus oldStatus;
        private final SpotStatus newStatus;
        private final StatusSource source;
        private final String reason;
        private final LocalDateTime changedAt;
        private final UserRef changedBy;

        HistoryRow(SpotStatusHistory h, UserRef user) {
            this.oldStatus = h.getOldStatus();
            this.newStatus = h.getNewStatus();
            this.source = h.getSource();
            this.reason = h.getReason();
            this.changedAt = h.getChangedAt();
            this.changedBy = user;
        }

        public SpotStatus getOldStatus() {
            return oldStatus;
        }

        public SpotStatus getNewStatus() {
            return newStatus;
        }

        public StatusSource getSource() {
            return source;
        }

        public String getReason() {
            return reason;
        }

        public LocalDateTime getChangedAt() {
            return changedAt;
        }

        public UserRef getChangedBy() {
            return changedBy;
        }
    }
}
