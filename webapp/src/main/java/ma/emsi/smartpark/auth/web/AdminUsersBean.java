package ma.emsi.smartpark.auth.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.service.AdminService;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.error.BusinessException;

/** Page admin/users.xhtml. Vue conservée entre l'affichage et le clic, comme ProfileBean. */
@Named
@ViewScoped
public class AdminUsersBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private AdminService admin;

    private List<User> users;
    private String fullName;
    private String email;
    private String password;
    private RoleName role = RoleName.MANAGER;

    @PostConstruct
    void load() {
        users = admin.users();
    }

    public String create() {
        return run(() -> admin.createStaff(fullName, email, password, role), "Compte créé");
    }

    public String setEnabled(long userId, boolean enabled) {
        return run(() -> admin.setEnabled(userId, enabled), enabled ? "Compte activé" : "Compte désactivé");
    }

    public String unlock(long userId) {
        return run(() -> admin.unlock(userId), "Compte débloqué");
    }

    public boolean locked(User user) {
        return user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now(ZoneOffset.UTC));
    }

    private static String run(Runnable action, String success) {
        FacesContext faces = FacesContext.getCurrentInstance();
        try {
            action.run();
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
            return null;
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        faces.addMessage(null, new FacesMessage(success));
        return "/admin/users?faces-redirect=true";
    }

    public RoleName[] getStaffRoles() {
        return new RoleName[] {RoleName.MANAGER, RoleName.AGENT};
    }

    public List<User> getUsers() {
        return users;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public RoleName getRole() {
        return role;
    }

    public void setRole(RoleName role) {
        this.role = role;
    }
}
