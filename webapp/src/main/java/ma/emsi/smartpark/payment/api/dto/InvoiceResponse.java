package ma.emsi.smartpark.payment.api.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import ma.emsi.smartpark.payment.model.Invoice;

/** Facture renvoyée par l'API ; le PDF est sur /api/invoices/{id}/pdf. */
public record InvoiceResponse(long id, long paymentId, String number, BigDecimal parkingAmount, BigDecimal discount,
                              BigDecimal penalty, BigDecimal total, LocalDateTime issuedAt) {

    public static InvoiceResponse of(Invoice i) {
        return new InvoiceResponse(i.getId(), i.getPayment().getId(), i.getNumber(), i.getParkingAmount(), i.getDiscount(),
                i.getPenalty(), i.getTotal(), i.getIssuedAt());
    }
}
