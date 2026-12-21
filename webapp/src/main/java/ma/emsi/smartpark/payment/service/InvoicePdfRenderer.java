package ma.emsi.smartpark.payment.service;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import ma.emsi.smartpark.payment.model.Invoice;

/** Facture PDF (OpenPDF). Sans état : reçoit les textes déjà résolus. */
public final class InvoicePdfRenderer {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private InvoicePdfRenderer() {
    }

    /**
     * @param customer nom et e-mail du conducteur
     * @param object   objet facturé (réservation et parking, ou abonnement)
     */
    public static byte[] render(Invoice invoice, String customer, String object) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 50, 50, 50, 50);
        try {
            PdfWriter.getInstance(document, out);
            document.open();
            Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20);
            Font bold = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 11);
            Font normal = FontFactory.getFont(FontFactory.HELVETICA, 11);

            document.add(new Paragraph("SmartPark", title));
            document.add(new Paragraph("Facture " + invoice.getNumber(), bold));
            document.add(new Paragraph("Émise le " + DATE.format(invoice.getIssuedAt()) + " (UTC)", normal));
            document.add(new Paragraph(" "));
            document.add(new Paragraph("Client : " + customer, normal));
            document.add(new Paragraph("Objet : " + object, normal));
            if (invoice.getPayment().getTransactionRef() != null) {
                document.add(new Paragraph("Transaction : " + invoice.getPayment().getTransactionRef()
                        + (invoice.getPayment().getCardLast4() == null ? "" : " – carte •••• " + invoice.getPayment().getCardLast4()),
                        normal));
            }
            document.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setWidths(new float[] {3, 1});
            row(table, "Stationnement", invoice.getParkingAmount(), normal);
            row(table, "Remise", invoice.getDiscount().negate(), normal);
            row(table, "Pénalité", invoice.getPenalty(), normal);
            row(table, "Total TTC", invoice.getTotal(), bold);
            document.add(table);

            document.add(new Paragraph(" "));
            document.add(new Paragraph("Paiement simulé – document sans valeur comptable (projet pédagogique).",
                    FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 9)));
            document.close();
        } catch (DocumentException e) {
            throw new IllegalStateException("Génération du PDF impossible", e);
        }
        return out.toByteArray();
    }

    private static void row(PdfPTable table, String label, BigDecimal amount, Font font) {
        table.addCell(new PdfPCell(new Paragraph(label, font)));
        PdfPCell value = new PdfPCell(new Paragraph(amount.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + " MAD", font));
        value.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(value);
    }
}
