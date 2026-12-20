package ma.emsi.smartpark.auth.web;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.util.List;
import ma.emsi.smartpark.auth.model.AuditLog;
import ma.emsi.smartpark.auth.service.AdminService;

/** Page admin/audit.xhtml. */
@Named
@RequestScoped
public class AuditBean {

    @Inject
    private AdminService admin;

    private List<AuditLog> entries;

    public List<AuditLog> getEntries() {
        if (entries == null) {
            entries = admin.latestAudit();
        }
        return entries;
    }
}
