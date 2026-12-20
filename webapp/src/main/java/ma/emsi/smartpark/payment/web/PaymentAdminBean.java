package ma.emsi.smartpark.payment.web;

import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import ma.emsi.smartpark.common.enums.PaymentStatus;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.common.web.FacesMessages;
import ma.emsi.smartpark.payment.model.PaymentType;
import ma.emsi.smartpark.payment.service.PaymentAdminService;
import ma.emsi.smartpark.payment.service.dto.RefundRequest;

/**
 * Contrôleur de manager/payments.xhtml : suivi des paiements et remboursements.
 * Les filtres arrivent en Ajax sans action : la période recharge la liste, les autres filtres sont appliqués
 * à la lecture.
 */
@Named
@ViewScoped
public class PaymentAdminBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private PaymentAdminService admin;

    private LocalDate from = LocalDate.now().withDayOfMonth(1);
    private LocalDate to;
    private String search;
    private String statusFilter = "";
    private String purposeFilter = "";

    private List<PaymentView> rows;
    private LocalDate loadedFrom;
    private LocalDate loadedTo;

    private PaymentView selected;
    private BigDecimal refundAmount;
    private String refundReason;

    private List<PaymentView> all() {
        if (rows == null || !Objects.equals(from, loadedFrom) || !Objects.equals(to, loadedTo)) {
            loadedFrom = from;
            loadedTo = to;
            try {
                rows = admin.list(from, to).stream()
                        .map(r -> new PaymentView(r.payment(), r.driver(), r.parkingName())).toList();
            } catch (BusinessException e) {
                rows = List.of();
                FacesMessages.error(e);
            }
        }
        return rows;
    }

    public List<PaymentView> getPayments() {
        return all().stream()
                .filter(p -> statusFilter == null || statusFilter.isBlank() || p.getStatus().name().equals(statusFilter))
                .filter(p -> purposeFilter == null || purposeFilter.isBlank() || p.getPurpose().name().equals(purposeFilter))
                .filter(p -> p.matches(search))
                .toList();
    }

    /** Débits encaissés sur la liste filtrée (remboursements non déduits). */
    public BigDecimal getRevenue() {
        return getPayments().stream()
                .filter(p -> p.getType() == PaymentType.CHARGE
                        && (p.getStatus() == PaymentStatus.SUCCEEDED || p.getStatus() == PaymentStatus.REFUNDED))
                .map(PaymentView::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public BigDecimal getRefundedTotal() {
        return getPayments().stream().filter(p -> p.getType() == PaymentType.REFUND)
                .map(PaymentView::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public void select(PaymentView payment) {
        selected = payment;
        refundAmount = payment == null ? null : payment.getAmount();
        refundReason = null;
    }

    public void refund() {
        if (selected == null) {
            return;
        }
        try {
            admin.refund(selected.getId(), new RefundRequest(refundAmount, refundReason));
            FacesMessages.info("Remboursement de " + refundAmount + " MAD enregistré");
            selected = null;
            rows = null;
        } catch (BusinessException e) {
            FacesMessages.error(e);
        }
    }

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
    }

    public String getSearch() {
        return search;
    }

    public void setSearch(String search) {
        this.search = search;
    }

    public String getStatusFilter() {
        return statusFilter;
    }

    public void setStatusFilter(String statusFilter) {
        this.statusFilter = statusFilter;
    }

    public String getPurposeFilter() {
        return purposeFilter;
    }

    public void setPurposeFilter(String purposeFilter) {
        this.purposeFilter = purposeFilter;
    }

    public PaymentView getSelected() {
        return selected;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(BigDecimal refundAmount) {
        this.refundAmount = refundAmount;
    }

    public String getRefundReason() {
        return refundReason;
    }

    public void setRefundReason(String refundReason) {
        this.refundReason = refundReason;
    }
}
