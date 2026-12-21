package ma.emsi.smartpark.access.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import ma.emsi.smartpark.access.service.AccessRefused;
import ma.emsi.smartpark.access.service.AccessService;
import ma.emsi.smartpark.access.service.PassageResult;
import ma.emsi.smartpark.access.service.PassageResult.Outcome;
import ma.emsi.smartpark.access.service.ScanRequest;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.ParkingOption;
import ma.emsi.smartpark.common.web.ParkingOptions;

/** Page de scan de l'agent. Ajax : la caméra et le parking choisi restent en place d'un scan à l'autre. */
@Named
@ViewScoped
public class ScanBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final ZoneId MOROCCO = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Inject
    private AccessService access;

    @Inject
    private ParkingOptions parkingOptions;

    private List<ParkingOption> parkings = List.of();
    private Long parkingId;
    private String token;
    private String cardNumber;
    private transient PassageResult result;
    private String error;
    /** Reste à payer affiché : le jeton est gardé pour encaisser ou laisser sortir. */
    private boolean paymentRequired;

    @PostConstruct
    void init() {
        parkings = parkingOptions.forCurrentUser();
        parkingId = parkings.isEmpty() ? null : parkings.get(0).getId();
    }

    public void scan() {
        pass(null, false);
    }

    public void pay() {
        if (cardNumber == null || cardNumber.isBlank()) {
            pass(null, false);
            error = "Saisissez le numéro de la carte de test";
            return;
        }
        pass(cardNumber, false);
    }

    public void payLater() {
        pass(null, true);
    }

    private void pass(String card, boolean later) {
        result = null;
        error = null;
        cardNumber = null;
        paymentRequired = false;
        if (parkingId == null || token == null || token.isBlank()) {
            error = "Choisissez le parking et scannez ou saisissez un code";
            return;
        }
        try {
            result = access.scan(new ScanRequest(parkingId, token, null, null, card, later));
            paymentRequired = result.outcome() == Outcome.PAYMENT_REQUIRED;
            if (!paymentRequired) {
                token = null;
            }
        } catch (AccessRefused e) {
            error = "Accès refusé : " + e.getMessage();
            token = null;
        } catch (BusinessException e) {
            error = e.getMessage();
        }
    }

    /** Date UTC de la base, affichée à l'heure du Maroc. */
    public String local(LocalDateTime utc) {
        return utc == null ? "" : utc.atZone(ZoneOffset.UTC).withZoneSameInstant(MOROCCO).format(DATE);
    }

    public String duration(Long minutes) {
        return minutes == null ? "" : minutes < 60 ? minutes + " min" : minutes / 60 + " h " + minutes % 60 + " min";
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

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getCardNumber() {
        return cardNumber;
    }

    public void setCardNumber(String cardNumber) {
        this.cardNumber = cardNumber;
    }

    public PassageResult getResult() {
        return result;
    }

    public String getError() {
        return error;
    }

    public boolean isPaymentRequired() {
        return paymentRequired;
    }
}
