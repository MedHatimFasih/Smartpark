package ma.emsi.smartpark.iot.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;
import ma.emsi.smartpark.contract.ParkingStructureService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.contract.dto.ZoneSummary;
import ma.emsi.smartpark.iot.model.Sensor;
import ma.emsi.smartpark.iot.model.SensorAssignment;
import ma.emsi.smartpark.iot.model.SensorMeasurement;
import ma.emsi.smartpark.iot.model.SensorRejectedMessage;
import ma.emsi.smartpark.iot.model.SensorStatus;
import ma.emsi.smartpark.iot.service.SensorService;

/**
 * Contrôleur de manager/sensors.xhtml : état des capteurs, enregistrement, association, historiques.
 * Les filtres arrivent en Ajax sans action : la liste est filtrée à la volée.
 */
@Named
@ViewScoped
public class SensorBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final int LOW_BATTERY = 20;

    @Inject
    private SensorService sensorService;

    @Inject
    private ParkingOptions parkingOptions;

    @Inject
    private ParkingStructureService structure;

    private List<ParkingOption> parkings = List.of();
    /** null = tous mes parkings. */
    private Long parkingId;
    private String statusFilter = "";
    /** "" = tous, ASSIGNED, FREE. */
    private String assignmentFilter = "";
    private String search;
    private List<SensorView> all = List.of();
    private Map<Long, SpotRef> spotRefs = new HashMap<>();
    private String newCode;
    private SensorView selected;
    private List<SensorMeasurement> measurements = List.of();
    private List<AssignmentView> assignments = List.of();
    private List<SensorRejectedMessage> rejectedMessages = List.of();
    private Long assignParkingId;
    private Long freeSpotsFor;
    private List<SpotRef> freeSpots = List.of();
    private Long targetSpotId;

    @PostConstruct
    public void init() {
        try {
            parkings = parkingOptions.forCurrentUser();
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Charge les capteurs de tous mes parkings, plus les capteurs libres. */
    public void refresh() {
        try {
            Map<Long, SensorView> byId = new LinkedHashMap<>();
            spotRefs = new HashMap<>();
            boolean first = true;
            for (ParkingOption parking : parkings) {
                spotRefs.putAll(spotRefsOf(parking));
                for (Sensor s : sensorService.list(parking.getId(), first)) {
                    byId.put(s.getId(), new SensorView(s, s.getSpotId() == null ? null : spotRefs.get(s.getSpotId()),
                            s.getSpotId() == null ? null : parking.getId()));
                }
                first = false;
            }
            all = new ArrayList<>(byId.values());
            if (selected != null) {
                long id = selected.getId();
                selected = all.stream().filter(v -> v.getId() == id).findFirst().orElse(null);
            }
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private Map<Long, SpotRef> spotRefsOf(ParkingOption parking) {
        Map<Long, ZoneSummary> zones = new HashMap<>();
        structure.activeZones(parking.getId()).forEach(z -> zones.put(z.id(), z));
        Map<Long, SpotRef> refs = new HashMap<>();
        for (SpotSummary s : sensorService.spotsOf(parking.getId()).values()) {
            ZoneSummary z = zones.get(s.zoneId());
            refs.put(s.id(), new SpotRef(s.id(), s.number(), z == null ? "?" : z.code(), z == null ? "" : z.label(), parking));
        }
        return refs;
    }

    private Stream<SensorView> inParking() {
        return all.stream().filter(s -> parkingId == null || s.getSpot() == null || Objects.equals(s.parkingId, parkingId));
    }

    public List<SensorView> getSensors() {
        String text = search == null ? "" : search.trim().toLowerCase();
        return inParking()
                .filter(s -> statusFilter == null || statusFilter.isEmpty() || s.getStatus().name().equals(statusFilter))
                .filter(s -> assignmentFilter == null || assignmentFilter.isEmpty()
                        || ("ASSIGNED".equals(assignmentFilter) == (s.getSpot() != null)))
                .filter(s -> text.isEmpty() || s.getCode().toLowerCase().contains(text)
                        || (s.getSpot() != null && s.getSpot().getNumber().toLowerCase().contains(text)))
                .toList();
    }

    public long getTotal() {
        return inParking().count();
    }

    public long getOnline() {
        return inParking().filter(s -> s.getStatus() == SensorStatus.ONLINE).count();
    }

    public long getOffline() {
        return inParking().filter(s -> s.getStatus() == SensorStatus.OFFLINE).count();
    }

    public long getLowBattery() {
        return inParking().filter(s -> s.getBattery() != null && s.getBattery() < LOW_BATTERY).count();
    }

    public void register() {
        try {
            sensorService.register(newCode);
            FacesMessages.info("Capteur " + newCode.trim().toUpperCase() + " enregistré");
            newCode = null;
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void select(SensorView sensor) {
        selected = sensor;
        targetSpotId = null;
        assignParkingId = sensor.parkingId;
        try {
            measurements = sensorService.measurements(sensor.getId(), 50);
            assignments = sensorService.assignments(sensor.getId()).stream()
                    .map(a -> new AssignmentView(a, spotRefs.get(a.getSpotId()))).toList();
            rejectedMessages = sensorService.rejectedMessages(sensor.getId(), 50);
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void assign() {
        if (selected == null || targetSpotId == null) {
            return;
        }
        try {
            sensorService.assign(selected.getId(), targetSpotId);
            FacesMessages.info("Capteur " + selected.getCode() + " associé");
            targetSpotId = null;
            freeSpotsFor = null;
            refresh();
            if (selected != null) {
                select(selected);
            }
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void unassign(SensorView sensor) {
        try {
            sensorService.unassign(sensor.getId());
            FacesMessages.info("Capteur " + sensor.getCode() + " retiré de sa place");
            freeSpotsFor = null;
            refresh();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    /** Places sans capteur du parking choisi dans le dialogue d'association. */
    public List<SpotRef> getFreeSpots() {
        if (!Objects.equals(freeSpotsFor, assignParkingId)) {
            freeSpotsFor = assignParkingId;
            freeSpots = List.of();
            if (assignParkingId != null) {
                try {
                    freeSpots = sensorService.spotsWithoutSensor(assignParkingId).stream()
                            .map(s -> spotRefs.get(s.id())).filter(Objects::nonNull).toList();
                } catch (BusinessException e) {
                    FacesMessages.error(e);
                }
            }
        }
        return freeSpots;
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

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public String getAssignmentFilter() {
        return assignmentFilter;
    }

    public void setAssignmentFilter(String assignmentFilter) {
        this.assignmentFilter = assignmentFilter;
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    public String getNewCode() {
        return newCode;
    }

    public void setNewCode(String newCode) {
        this.newCode = newCode;
    }

    public SensorView getSelected() {
        return selected;
    }

    public List<SensorMeasurement> getMeasurements() {
        return measurements;
    }

    public List<AssignmentView> getAssignments() {
        return assignments;
    }

    public List<SensorRejectedMessage> getRejectedMessages() {
        return rejectedMessages;
    }

    public Long getAssignParkingId() {
        return assignParkingId;
    }

    public void setAssignParkingId(Long assignParkingId) {
        this.assignParkingId = assignParkingId;
    }

    public Long getTargetSpotId() {
        return targetSpotId;
    }

    public void setTargetSpotId(Long targetSpotId) {
        this.targetSpotId = targetSpotId;
    }

    /** Capteur affiché, avec sa place (spot.number, spot.zone.code, spot.zone.parking.name). */
    public static class SensorView implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final String code;
        private final SensorStatus status;
        private final Integer battery;
        private final LocalDateTime lastSeenAt;
        private final LocalDateTime createdAt;
        private final SpotRef spot;
        private final Long parkingId;

        SensorView(Sensor s, SpotRef spot, Long parkingId) {
            this.id = s.getId();
            this.code = s.getCode();
            this.status = s.getStatus();
            this.battery = s.getBattery();
            this.lastSeenAt = s.getLastSeenAt();
            this.createdAt = s.getCreatedAt();
            this.spot = spot;
            this.parkingId = parkingId;
        }

        public long getId() {
            return id;
        }

        public String getCode() {
            return code;
        }

        public SensorStatus getStatus() {
            return status;
        }

        public Integer getBattery() {
            return battery;
        }

        public LocalDateTime getLastSeenAt() {
            return lastSeenAt;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public SpotRef getSpot() {
            return spot;
        }
    }

    /** Période d'association : spot, assignedAt, unassignedAt. */
    public static class AssignmentView implements Serializable {

        private static final long serialVersionUID = 1L;

        private final SpotRef spot;
        private final LocalDateTime assignedAt;
        private final LocalDateTime unassignedAt;
        private final Long assignedBy;

        AssignmentView(SensorAssignment a, SpotRef spot) {
            this.spot = spot != null ? spot : new SpotRef(a.getSpotId(), "#" + a.getSpotId(), "?", "", new ParkingOption(0, "—"));
            this.assignedAt = a.getAssignedAt();
            this.unassignedAt = a.getUnassignedAt();
            this.assignedBy = a.getAssignedBy();
        }

        public SpotRef getSpot() {
            return spot;
        }

        public LocalDateTime getAssignedAt() {
            return assignedAt;
        }

        public LocalDateTime getUnassignedAt() {
            return unassignedAt;
        }

        public Long getAssignedBy() {
            return assignedBy;
        }
    }
}
