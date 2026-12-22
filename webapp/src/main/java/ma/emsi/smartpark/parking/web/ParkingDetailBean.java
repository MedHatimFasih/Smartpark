package ma.emsi.smartpark.parking.web;

import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.enums.SpotStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.contract.SpotCommandService;
import ma.emsi.smartpark.contract.SpotQueryService;
import ma.emsi.smartpark.contract.dto.SpotSummary;
import ma.emsi.smartpark.parking.model.Parking;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.model.ParkingZone;
import ma.emsi.smartpark.parking.model.StaffRole;
import ma.emsi.smartpark.parking.service.ParkingService;
import ma.emsi.smartpark.parking.service.StaffService;
import ma.emsi.smartpark.parking.service.ZoneService;
import ma.emsi.smartpark.parking.service.dto.StaffRequest;
import ma.emsi.smartpark.parking.service.dto.ZoneRequest;

/**
 * Contrôleur de manager/parking.xhtml?id= : zones, places et personnel d'un parking.
 * Les places appartiennent à M3 : elles passent par les contrats SpotQueryService et SpotCommandService.
 */
@Named
@ViewScoped
public class ParkingDetailBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private ParkingService parkingService;

    @Inject
    private ZoneService zoneService;

    @Inject
    private StaffService staffService;

    @Inject
    private SpotQueryService spotQuery;

    @Inject
    private SpotCommandService spotCommands;

    private Long id;
    private Parking parking;
    private CapacityView capacity;
    private List<OpeningDay> openingDays = List.of();
    private List<ParkingZone> zones = List.of();
    private ZoneForm zone;
    private ParkingZone selectedZone;
    private List<SpotRow> spots = List.of();
    private SpotForm spot;
    private String spotPrefix;
    private int spotCount = 10;
    private SpotCategory spotCategory = SpotCategory.STANDARD;
    private List<StaffRow> staff = List.of();
    private List<UserRef> assignableUsers = List.of();
    private StaffRole assignableFor;
    private Long staffUserId;
    private StaffRole staffRole = StaffRole.AGENT;

    /** Appelé par f:viewAction après lecture du paramètre id. */
    public void load() {
        if (id == null) {
            notFound(BusinessException.notFound("Parking introuvable"));
            return;
        }
        try {
            parking = parkingService.get(id);
            capacity = new CapacityView(parkingService.capacity(id));
            openingDays = OpeningDay.fromJson(parking.getOpeningHours());
            zones = zoneService.list(id);
            if (selectedZone != null) {
                selectedZone = zones.stream().filter(z -> z.getId().equals(selectedZone.getId())).findFirst().orElse(null);
            }
            if (selectedZone == null && !zones.isEmpty()) {
                selectedZone = zones.get(0);
            }
            loadSpots();
            loadStaff();
        } catch (BusinessException e) {
            parking = null;
            notFound(e);
        }
    }

    private static void notFound(BusinessException e) {
        FacesMessages.error(e);
        FacesContext.getCurrentInstance().getExternalContext().setResponseStatus(e.getHttpStatus());
    }

    // ---------- Zones ----------

    public void newZone() {
        zone = new ZoneForm();
    }

    public void editZone(ParkingZone z) {
        zone = ZoneForm.of(z);
    }

    public void saveZone() {
        if (zone == null) {
            return;
        }
        ZoneRequest request = new ZoneRequest(zone.getCode(), zone.getLabel(), zone.getFloor(), zone.getVersion());
        try {
            if (zone.getId() == null) {
                zoneService.create(id, request);
            } else {
                zoneService.update(zone.getId(), request);
            }
            zone = null;
            FacesMessages.info("Zone enregistrée");
            load();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void deleteZone(ParkingZone z) {
        try {
            zoneService.delete(z.getId());
            if (selectedZone != null && selectedZone.getId().equals(z.getId())) {
                selectedZone = null;
            }
            FacesMessages.info("Zone supprimée, ses places sont désactivées");
            load();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void selectZone(ParkingZone z) {
        selectedZone = z;
        spot = null;
        loadSpots();
    }

    // ---------- Places (M3, par contrat) ----------

    public void newSpot() {
        spot = new SpotForm();
    }

    public void editSpot(SpotRow row) {
        spot = SpotForm.of(row);
    }

    public void saveSpot() {
        if (spot == null || selectedZone == null) {
            return;
        }
        try {
            if (spot.getId() == null) {
                spotCommands.create(selectedZone.getId(), spot.getNumber(), spot.getCategory(), spot.getWalkingMeters());
            } else {
                spotCommands.update(spot.getId(), spot.getNumber(), spot.getCategory(), spot.getWalkingMeters(), null);
            }
            spot = null;
            FacesMessages.info("Place enregistrée");
            load();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void deleteSpot(SpotRow row) {
        try {
            spotCommands.deactivate(row.getId());
            FacesMessages.info("Place désactivée");
            load();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void generateSpots() {
        if (selectedZone == null) {
            return;
        }
        try {
            String prefix = spotPrefix == null || spotPrefix.isBlank() ? selectedZone.getCode() : spotPrefix;
            int created = spotCommands.generate(selectedZone.getId(), prefix, spotCount, spotCategory);
            FacesMessages.info(created + " place(s) créée(s)");
            load();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    // ---------- Personnel ----------

    public void assignStaff() {
        if (staffUserId == null || staffRole == null) {
            return;
        }
        try {
            staffService.assign(id, new StaffRequest(staffUserId, staffRole));
            staffUserId = null;
            FacesMessages.info("Affectation enregistrée");
            loadStaff();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void unassign(StaffRow row) {
        try {
            staffService.unassign(id, row.getUser().getId());
            FacesMessages.info("Affectation retirée");
            loadStaff();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    private void loadSpots() {
        spots = selectedZone == null ? List.of()
                : spotQuery.findByZone(selectedZone.getId()).stream().map(SpotRow::new).toList();
        if (spotPrefix == null && selectedZone != null) {
            spotPrefix = selectedZone.getCode();
        }
    }

    private void loadStaff() {
        List<ParkingStaff> list = staffService.list(id);
        Map<Long, UserRef> users = staffService.users(list.stream().map(ParkingStaff::getUserId).toList());
        staff = list.stream().map(s -> new StaffRow(s, users.get(s.getUserId()))).toList();
        assignableFor = null;
    }

    /** Recharge la liste des comptes quand on change le rôle d'affectation. */
    public void changeStaffRole() {
        loadStaff();
    }

    // ---------- Accesseurs ----------

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Parking getParking() {
        return parking;
    }

    public CapacityView getCapacity() {
        return capacity;
    }

    public List<OpeningDay> getOpeningDays() {
        return openingDays;
    }

    public List<ParkingZone> getZones() {
        return zones;
    }

    public ZoneForm getZone() {
        return zone;
    }

    public ParkingZone getSelectedZone() {
        return selectedZone;
    }

    public List<SpotRow> getSpots() {
        return spots;
    }

    public SpotForm getSpot() {
        return spot;
    }

    public String getSpotPrefix() {
        return spotPrefix;
    }

    public void setSpotPrefix(String spotPrefix) {
        this.spotPrefix = spotPrefix;
    }

    public int getSpotCount() {
        return spotCount;
    }

    public void setSpotCount(int spotCount) {
        this.spotCount = spotCount;
    }

    public SpotCategory getSpotCategory() {
        return spotCategory;
    }

    public void setSpotCategory(SpotCategory spotCategory) {
        this.spotCategory = spotCategory;
    }

    public SpotCategory[] getCategories() {
        return SpotCategory.values();
    }

    public List<StaffRow> getStaff() {
        return staff;
    }

    /** Comptes du rôle choisi (le rôle change en Ajax, sans action) ; vide pour un gestionnaire. */
    public List<UserRef> getAssignableUsers() {
        if (staffRole != assignableFor) {
            assignableFor = staffRole;
            try {
                assignableUsers = staffService.assignableUsers(staffRole == null ? null : RoleName.valueOf(staffRole.name()));
            } catch (BusinessException e) {
                assignableUsers = List.of();
            }
        }
        return assignableUsers;
    }

    public Long getStaffUserId() {
        return staffUserId;
    }

    public void setStaffUserId(Long staffUserId) {
        this.staffUserId = staffUserId;
    }

    public StaffRole getStaffRole() {
        return staffRole;
    }

    public void setStaffRole(StaffRole staffRole) {
        this.staffRole = staffRole;
    }

    public StaffRole[] getStaffRoles() {
        return StaffRole.values();
    }

    // ---------- Classes de formulaire et d'affichage ----------

    /** Formulaire de zone. */
    public static class ZoneForm implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long id;
        private String code;
        private String label;
        private int floor;
        private Integer version;

        static ZoneForm of(ParkingZone z) {
            ZoneForm f = new ZoneForm();
            f.id = z.getId();
            f.code = z.getCode();
            f.label = z.getLabel();
            f.floor = z.getFloor();
            f.version = z.getVersion();
            return f;
        }

        public Long getId() {
            return id;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public int getFloor() {
            return floor;
        }

        public void setFloor(int floor) {
            this.floor = floor;
        }

        public Integer getVersion() {
            return version;
        }
    }

    /** Place affichée (copie du contrat SpotSummary, lisible par l'EL). */
    public static class SpotRow implements Serializable {

        private static final long serialVersionUID = 1L;

        private final long id;
        private final String number;
        private final SpotCategory category;
        private final SpotStatus status;
        private final int walkingMeters;

        SpotRow(SpotSummary s) {
            this.id = s.id();
            this.number = s.number();
            this.category = s.category();
            this.status = s.status();
            this.walkingMeters = s.walkingMeters();
        }

        public long getId() {
            return id;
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

    /** Formulaire de place. */
    public static class SpotForm implements Serializable {

        private static final long serialVersionUID = 1L;

        private Long id;
        private String number;
        private SpotCategory category = SpotCategory.STANDARD;
        private int walkingMeters;

        static SpotForm of(SpotRow row) {
            SpotForm f = new SpotForm();
            f.id = row.getId();
            f.number = row.getNumber();
            f.category = row.getCategory();
            f.walkingMeters = row.getWalkingMeters();
            return f;
        }

        public Long getId() {
            return id;
        }

        public String getNumber() {
            return number;
        }

        public void setNumber(String number) {
            this.number = number;
        }

        public SpotCategory getCategory() {
            return category;
        }

        public void setCategory(SpotCategory category) {
            this.category = category;
        }

        public int getWalkingMeters() {
            return walkingMeters;
        }

        public void setWalkingMeters(int walkingMeters) {
            this.walkingMeters = walkingMeters;
        }
    }

    /** Affectation affichée : user.fullName, user.email, staffRole, assignedAt. */
    public static class StaffRow implements Serializable {

        private static final long serialVersionUID = 1L;

        private final UserRef user;
        private final StaffRole staffRole;
        private final LocalDateTime assignedAt;

        StaffRow(ParkingStaff s, UserRef user) {
            this.user = user == null ? new UserRef(s.getUserId(), "#" + s.getUserId(), "") : user;
            this.staffRole = s.getStaffRole();
            this.assignedAt = s.getAssignedAt();
        }

        public UserRef getUser() {
            return user;
        }

        public StaffRole getStaffRole() {
            return staffRole;
        }

        public LocalDateTime getAssignedAt() {
            return assignedAt;
        }
    }
}
