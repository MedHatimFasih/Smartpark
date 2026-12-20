package ma.emsi.smartpark.payment.api;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.List;
import ma.emsi.smartpark.payment.api.dto.InvoiceResponse;
import ma.emsi.smartpark.payment.service.DriverBillingService;

/** API REST de M8 : /api/invoices (factures du conducteur, PDF). */
@Path("/invoices")
public class InvoiceResource {

    @Inject
    private DriverBillingService driver;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    public List<InvoiceResponse> mine() {
        return driver.myInvoices().stream().map(InvoiceResponse::of).toList();
    }

    /** Conducteur concerné, personnel du parking ou administrateur. */
    @GET
    @Path("/{id}/pdf")
    @Produces("application/pdf")
    public Response pdf(@PathParam("id") long id) {
        DriverBillingService.InvoicePdf pdf = driver.invoicePdf(id);
        return Response.ok(pdf.content())
                .header("Content-Disposition", "attachment; filename=\"" + pdf.fileName() + "\"")
                .build();
    }
}
