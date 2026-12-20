package ma.emsi.smartpark.reservation.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.VehicleOption;
import ma.emsi.smartpark.reservation.service.ReservationService;
import ma.emsi.smartpark.reservation.service.ReservationService.Booking;
import ma.emsi.smartpark.reservation.service.ReservationService.ReservationRequest;
import ma.emsi.smartpark.reservation.service.ScoringService.Scored;

/**
 * Page driver/reserve.xhtml : assistant en 3 écrans (créneau et véhicule, place proposée et devis, confirmation).
 * Une clé unique par assistant : double clic, rafraîchissement ou second envoi rendent la même réservation.
 */
@Named
@ViewScoped
public class ReserveBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Une place proposée (classe et non record : Jakarta EL 5 ne lit pas les records). */
    public static class Proposal implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String parkingName;
        private final String spotNumber;
        private final SpotCategory category;
        private final BigDecimal total;
        private final long distanceMeters;

        Proposal(Scored s) {
            this.parkingName = s.candidate().parkingName();
            this.spotNumber = s.candidate().spotNumber();
            this.category = s.candidate().category();
            this.total = ReservationService.price(s.candidate().total());
            this.distanceMeters = Math.round(s.candidate().distanceMeters());
        }

        public String getParkingName() { return parkingName; }
        public String getSpotNumber() { return spotNumber; }
        public SpotCategory getCategory() { return category; }
        public BigDecimal getTotal() { return total; }
        public long getDistanceMeters() { return distanceMeters; }
    }

    @Inject
    private ReservationService service;

    private final String idempotencyKey = UUID.randomUUID().toString();
    private int step = 1;
    private List<VehicleOption> vehicles;
    private List<String> profiles;
    private Long vehicleId;
    private String date;
    private String startTime;
    private String endTime;
    private String profile;
    private Double latitude;
    private Double longitude;
    private Long parkingId;
    private List<Proposal> proposals = List.of();
    private String confirmedPlace;
    private String confirmedStart;
    private String confirmedEnd;
    private BigDecimal confirmedPrice;

    @PostConstruct
    void init() {
        vehicles = service.myVehicles();
        profiles = service.profiles();
        if (!vehicles.isEmpty()) {
            vehicleId = vehicles.get(0).id();
        }
        // Parking choisi depuis la recherche : ?parking=N
        String parking = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get("parking");
        if (parking != null && parking.matches("[0-9]{1,9}")) {
            parkingId = Long.valueOf(parking);
        }
        // Par défaut : prochain quart d'heure, pour 2 h, heure du Maroc
        ZonedDateTime now = ZonedDateTime.now(ReservationService.LOCAL_ZONE).truncatedTo(ChronoUnit.MINUTES);
        ZonedDateTime start = now.plusMinutes(15 - now.getMinute() % 15);
        date = start.toLocalDate().toString();
        startTime = start.toLocalTime().toString();
        endTime = start.plusHours(2).toLocalTime().toString();
    }

    /** Écran 1 → 2 : place proposée par le score et devis. */
    public String propose() {
        try {
            List<Scored> ranked = service.propose(request());
            if (ranked.isEmpty()) {
                error("Aucune place disponible pour ce créneau. Essayez un autre horaire ou un rayon plus grand.");
                return null;
            }
            proposals = ranked.stream().limit(3).map(Proposal::new).toList();
            step = 2;
        } catch (BusinessException e) {
            error(e.getMessage());
        }
        return null;
    }

    /** Écran 2 → 3 : réservation sous verrou. */
    public String confirm() {
        try {
            Booking booking = service.reserve(request(), idempotencyKey);
            confirmedPlace = booking.spot() == null ? "Place n° " + booking.reservation().getSpotId()
                    : booking.spot().parkingName() + " · place " + booking.spot().number();
            confirmedStart = ReservationService.local(booking.reservation().getStartTime());
            confirmedEnd = ReservationService.local(booking.reservation().getEndTime());
            confirmedPrice = ReservationService.price(booking.reservation().getGuaranteedPrice());
            step = 3;
        } catch (BusinessException e) {
            error(e.getMessage());
        }
        return null;
    }

    public String back() {
        step = 1;
        return null;
    }

    /** Heures saisies au Maroc, converties en UTC ; une fin avant le début tombe le lendemain. */
    private ReservationRequest request() {
        if (vehicleId == null) {
            throw new BusinessException(400, "VALIDATION", "Ajoutez d'abord un véhicule dans votre profil");
        }
        try {
            LocalDate day = LocalDate.parse(date);
            LocalDateTime start = toUtc(day, LocalTime.parse(startTime));
            LocalDateTime end = toUtc(day, LocalTime.parse(endTime));
            if (!end.isAfter(start)) {
                end = toUtc(day.plusDays(1), LocalTime.parse(endTime));
            }
            return new ReservationRequest(vehicleId, start, end, latitude, longitude, parkingId, profile, null);
        } catch (DateTimeParseException | NullPointerException e) {
            throw new BusinessException(400, "VALIDATION", "Date ou heure invalide");
        }
    }

    private static LocalDateTime toUtc(LocalDate day, LocalTime time) {
        return day.atTime(time).atZone(ReservationService.LOCAL_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static void error(String message) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, message, null));
    }

    public int getStep() { return step; }
    public List<VehicleOption> getVehicles() { return vehicles; }
    public List<String> getProfiles() { return profiles; }
    public Long getVehicleId() { return vehicleId; }
    public void setVehicleId(Long vehicleId) { this.vehicleId = vehicleId; }
    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }
    public String getStartTime() { return startTime; }
    public void setStartTime(String startTime) { this.startTime = startTime; }
    public String getEndTime() { return endTime; }
    public void setEndTime(String endTime) { this.endTime = endTime; }
    public String getProfile() { return profile; }
    public void setProfile(String profile) { this.profile = profile; }
    public Double getLatitude() { return latitude; }
    public void setLatitude(Double latitude) { this.latitude = latitude; }
    public Double getLongitude() { return longitude; }
    public void setLongitude(Double longitude) { this.longitude = longitude; }
    public Long getParkingId() { return parkingId; }
    public void setParkingId(Long parkingId) { this.parkingId = parkingId; }
    public List<Proposal> getProposals() { return proposals; }
    public String getConfirmedPlace() { return confirmedPlace; }
    public String getConfirmedStart() { return confirmedStart; }
    public String getConfirmedEnd() { return confirmedEnd; }
    public BigDecimal getConfirmedPrice() { return confirmedPrice; }
}
