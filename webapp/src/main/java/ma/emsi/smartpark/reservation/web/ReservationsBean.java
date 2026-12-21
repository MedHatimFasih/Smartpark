package ma.emsi.smartpark.reservation.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.enums.ReservationStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.contract.dto.QrCode;
import ma.emsi.smartpark.reservation.model.Reservation;
import ma.emsi.smartpark.reservation.model.ReservationHistory;
import ma.emsi.smartpark.reservation.repository.ReservationLookups.SpotLabel;
import ma.emsi.smartpark.reservation.service.ReservationService;

/** Page driver/reservations.xhtml : historique, annulation et prolongation. */
@Named
@ViewScoped
public class ReservationsBean implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Une ligne du tableau (classe et non record : Jakarta EL 5 ne lit pas les records). */
    public static class Row implements Serializable {
        private static final long serialVersionUID = 1L;
        private final long id;
        private final String start;
        private final String end;
        private final String place;
        private final String plate;
        private final ReservationStatus status;
        private final BigDecimal price;
        private final boolean cancellable;
        private final boolean extendable;
        private final LocalDateTime endUtc;
        private int extraMinutes = 60;
        private final List<String> history;
        private final String qrImage;
        private final String qrToken;

        Row(Reservation r, SpotLabel spot, String plate, List<String> history, boolean cancellable, boolean extendable, QrCode qr) {
            this.id = r.getId();
            this.start = ReservationService.local(r.getStartTime());
            this.end = ReservationService.local(r.getEndTime());
            this.place = spot == null ? "Place n° " + r.getSpotId() : spot.parkingName() + " · place " + spot.number();
            this.plate = plate;
            this.status = r.getStatus();
            this.price = ReservationService.price(r.getGuaranteedPrice());
            this.cancellable = cancellable;
            this.extendable = extendable;
            this.endUtc = r.getEndTime();
            this.history = history;
            this.qrImage = qr == null ? null : qr.image();
            this.qrToken = qr == null ? null : qr.token();
        }

        public long getId() { return id; }
        public String getStart() { return start; }
        public String getEnd() { return end; }
        public String getPlace() { return place; }
        public String getPlate() { return plate; }
        public ReservationStatus getStatus() { return status; }
        public BigDecimal getPrice() { return price; }
        public boolean isCancellable() { return cancellable; }
        public boolean isExtendable() { return extendable; }
        public int getExtraMinutes() { return extraMinutes; }
        public void setExtraMinutes(int extraMinutes) { this.extraMinutes = extraMinutes; }
        public List<String> getHistory() { return history; }
        public String getQrImage() { return qrImage; }
        public String getQrToken() { return qrToken; }
    }

    /** Pénalité d'absence à payer. */
    public static class Penalty implements Serializable {
        private static final long serialVersionUID = 1L;
        private final long id;
        private final String label;
        private final BigDecimal amount;
        private String cardNumber;

        Penalty(long id, String label, BigDecimal amount) {
            this.id = id;
            this.label = label;
            this.amount = amount;
        }

        public long getId() { return id; }
        public String getLabel() { return label; }
        public BigDecimal getAmount() { return amount; }
        public String getCardNumber() { return cardNumber; }
        public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
    }

    @Inject
    private ReservationService service;

    private List<Row> rows;
    private List<Penalty> penalties;

    @PostConstruct
    void load() {
        List<Reservation> list = service.list();
        Map<Long, SpotLabel> spots = service.spotLabels(list);
        Map<Long, String> plates = service.plates(list);
        Map<Long, List<String>> history = service.history(list.stream().map(Reservation::getId).toList()).stream()
                .collect(Collectors.groupingBy(ReservationHistory::getReservationId,
                        Collectors.mapping(ReservationsBean::describe, Collectors.toList())));
        rows = list.stream().map(r -> new Row(r, spots.get(r.getSpotId()), plates.get(r.getVehicleId()),
                history.getOrDefault(r.getId(), List.of()), service.cancellable(r), service.extendable(r), service.qr(r).orElse(null))).toList();
        Map<Long, BigDecimal> due = service.noShowPenalties(list);
        penalties = rows.stream().filter(r -> due.containsKey(r.getId()))
                .map(r -> new Penalty(r.getId(), r.getPlace() + ", " + r.getStart(), ReservationService.price(due.get(r.getId())))).toList();
    }

    private static String describe(ReservationHistory h) {
        return ReservationService.local(h.getChangedAt()) + " : " + label(h.getStatus())
                + (h.getReason() == null ? "" : " (" + h.getReason() + ")")
                + (h.getAuthorId() == null ? " · système" : "");
    }

    static String label(ReservationStatus status) {
        return switch (status) {
            case CONFIRMEE -> "confirmée";
            case EN_COURS -> "en cours";
            case TERMINEE -> "terminée";
            case ANNULEE -> "annulée";
            case EXPIREE -> "expirée";
        };
    }

    public String cancel(long reservationId) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            BigDecimal refunded = service.cancel(reservationId, null);
            faces.addMessage(null, new FacesMessage("Réservation annulée."
                    + (refunded.signum() > 0 ? " " + ReservationService.price(refunded) + " DH vous sont remboursés." : "")));
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        return "/driver/reservations?faces-redirect=true";
    }

    /** Nouvelle fin comptée depuis la fin affichée : un double envoi ne prolonge pas deux fois. */
    public String extend(Row row) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            Reservation r = service.extend(row.id, row.endUtc.plusMinutes(row.extraMinutes));
            faces.addMessage(null, new FacesMessage("Réservation prolongée jusqu'au " + ReservationService.local(r.getEndTime())
                    + ". Nouveau prix : " + ReservationService.price(r.getGuaranteedPrice()) + " DH."
                    + (service.paid(r.getId()) ? " Vous avez déjà payé : la différence se règle à la sortie." : "")));
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        return "/driver/reservations?faces-redirect=true";
    }

    public String payPenalty(Penalty penalty) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            PaymentResult result = service.payNoShow(penalty.getId(), penalty.getCardNumber());
            faces.addMessage(null, result.status() == PaymentStatus.SUCCEEDED ? new FacesMessage("Pénalité payée.")
                    : new FacesMessage(FacesMessage.SEVERITY_ERROR, result.message(), null));
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        return "/driver/reservations?faces-redirect=true";
    }

    public List<Penalty> getPenalties() {
        return penalties;
    }

    public List<Row> getRows() {
        return rows;
    }
}
