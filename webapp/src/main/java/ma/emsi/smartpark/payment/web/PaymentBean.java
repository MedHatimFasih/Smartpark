package ma.emsi.smartpark.payment.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.ByteArrayInputStream;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.contract.dto.PaymentResult;
import ma.emsi.smartpark.payment.model.Invoice;
import ma.emsi.smartpark.payment.model.Payment;
import ma.emsi.smartpark.payment.model.Subscription;
import ma.emsi.smartpark.payment.service.DriverBillingService;
import ma.emsi.smartpark.payment.service.Plan;
import ma.emsi.smartpark.payment.service.SubscriptionService;
import ma.emsi.smartpark.payment.service.dto.PayRequest;
import ma.emsi.smartpark.payment.service.dto.PayableReservation;
import org.primefaces.model.DefaultStreamedContent;
import org.primefaces.model.StreamedContent;

/** Contrôleur de driver/payments.xhtml : à payer, historique, factures, abonnement. */
@Named
@ViewScoped
public class PaymentBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private DriverBillingService billing;

    @Inject
    private SubscriptionService subscriptions;

    private List<PayableReservation> payable = List.of();
    private List<PaymentView> payments = List.of();
    private BigDecimal totalPaid = BigDecimal.ZERO;
    private List<Invoice> invoices = List.of();
    private Subscription subscription;
    private String statusFilter = "";

    private PayableReservation toPay;
    private String cardNumber;
    private String cardHolder;
    private String cardExpiry;

    @PostConstruct
    public void init() {
        reload();
    }

    private void reload() {
        try {
            payable = billing.payable();
            List<Payment> lines = billing.myPayments();
            payments = lines.stream().map(p -> new PaymentView(p, null, null)).toList();
            totalPaid = DriverBillingService.paidTotal(lines);
            invoices = billing.myInvoices();
            subscription = subscriptions.current().orElse(null);
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void selectToPay(PayableReservation item) {
        toPay = item;
        cardNumber = null;
        cardHolder = null;
        cardExpiry = null;
    }

    /** Paiement : un refus est un avertissement (la ligne FAILED s'affiche), pas une erreur qui garde le dialogue. */
    public void pay() {
        if (toPay == null) {
            return;
        }
        try {
            PaymentResult result = billing.pay(new PayRequest(toPay.getReservationId(), cardNumber, cardHolder, cardExpiry));
            if (result.status() == PaymentStatus.SUCCEEDED) {
                FacesMessages.info("Paiement accepté : facture disponible dans l'onglet Factures");
            } else {
                FacesMessages.warn(result.message());
            }
            toPay = null;
            cardNumber = null;
            reload();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public void subscribe(Plan plan) {
        try {
            PaymentResult result = subscriptions.subscribe(plan.getCode(), null);
            if (result.status() == PaymentStatus.SUCCEEDED) {
                FacesMessages.info("Abonnement " + plan.getLabel() + " activé");
            } else {
                FacesMessages.warn(result.message());
            }
            reload();
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public StreamedContent invoicePdf(Invoice invoice) {
        try {
            DriverBillingService.InvoicePdf pdf = billing.invoicePdf(invoice.getId());
            return DefaultStreamedContent.builder()
                    .name(pdf.fileName())
                    .contentType("application/pdf")
                    .stream(() -> new ByteArrayInputStream(pdf.content()))
                    .build();
        } catch (BusinessException e) {
            FacesMessages.error(e);
            return null;
        }
    }

    public List<PayableReservation> getPayable() {
        return payable;
    }

    /** Historique filtré par statut ("" = tous). */
    public List<PaymentView> getPayments() {
        if (statusFilter == null || statusFilter.isBlank()) {
            return payments;
        }
        return payments.stream().filter(p -> p.getStatus().name().equals(statusFilter)).toList();
    }

    public BigDecimal getTotalPaid() {
        return totalPaid;
    }

    public List<Invoice> getInvoices() {
        return invoices;
    }

    public Subscription getSubscription() {
        return subscription;
    }

    public List<Plan> getPlans() {
        return subscriptions.plans();
    }

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public PayableReservation getToPay() {
        return toPay;
    }

    public String getCardNumber() {
        return cardNumber;
    }

    public void setCardNumber(String cardNumber) {
        this.cardNumber = cardNumber;
    }

    public String getCardHolder() {
        return cardHolder;
    }

    public void setCardHolder(String cardHolder) {
        this.cardHolder = cardHolder;
    }

    public String getCardExpiry() {
        return cardExpiry;
    }

    public void setCardExpiry(String cardExpiry) {
        this.cardExpiry = cardExpiry;
    }
}
