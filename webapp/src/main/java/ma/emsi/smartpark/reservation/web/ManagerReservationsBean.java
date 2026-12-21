package ma.emsi.smartpark.reservation.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.SpotLabel;
import ma.emsi.smartpark.reservation.service.ReservationService;

/** Page manager/reservations.xhtml : réservations à venir, annulation pour motif de service. */
@Named
@ViewScoped
public class ManagerReservationsBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Une ligne du tableau (classe et non record : Jakarta EL 5 ne lit pas les records). */
    public static class Row implements Serializable {
        private static final long serialVersionUID = 1L;
        private final long id;
        private final String start;
        private final String end;
        private final String parking;
        private final String spot;
        private final String plate;
        private final BigDecimal price;

        Row(Reservation r, SpotLabel spot, String plate) {
            this.id = r.getId();
            this.start = ReservationService.local(r.getStartTime());
            this.end = ReservationService.local(r.getEndTime());
            this.parking = spot == null ? "" : spot.parkingName();
            this.spot = spot == null ? "n° " + r.getSpotId() : spot.number();
            this.plate = plate == null ? "" : plate;
            this.price = ReservationService.price(r.getGuaranteedPrice());
        }

        public long getId() { return id; }
        public String getStart() { return start; }
        public String getEnd() { return end; }
        public String getParking() { return parking; }
        public String getSpot() { return spot; }
        public String getPlate() { return plate; }
        public BigDecimal getPrice() { return price; }
    }

    @Inject
    private ReservationService service;

    private List<Row> all;
    private List<Row> rows;
    private String search;
    private Row selected;
    private String reason;

    @PostConstruct
    void load() {
        List<Reservation> list = service.confirmed();
        Map<Long, SpotLabel> spots = service.spotLabels(list);
        Map<Long, String> plates = service.plates(list);
        all = list.stream().map(r -> new Row(r, spots.get(r.getSpotId()), plates.get(r.getVehicleId()))).toList();
        filter();
    }

    /** Recherche par plaque, parking, place ou numéro de réservation. */
    public void filter() {
        String text = search == null ? "" : search.strip().toLowerCase(Locale.ROOT);
        rows = all.stream().filter(r -> (r.plate + " " + r.parking + " " + r.spot + " " + r.id).toLowerCase(Locale.ROOT).contains(text)).toList();
    }

    public void select(Row row) {
        selected = row;
        reason = null;
    }

    public void cancel() {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            service.cancel(selected.id, reason);
            faces.addMessage(null, new FacesMessage("Réservation n° " + selected.id + " annulée", "Le conducteur est prévenu."
                    + (service.paid(selected.id) ? " Elle était déjà payée : remboursez-la dans « Paiements »." : "")));
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
        }
        load();
    }

    public List<Row> getRows() { return rows; }
    public String getSearch() { return search; }
    public void setSearch(String search) { this.search = search; }
    public Row getSelected() { return selected; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
