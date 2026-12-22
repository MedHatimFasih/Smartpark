package ma.emsi.smartpark.auth.web;

import jakarta.annotation.PostConstruct;
import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;
import ma.emsi.smartpark.auth.service.PasswordResetService;
import ma.emsi.smartpark.common.error.BusinessException;

/** Pages forgot-password.xhtml et reset-password.xhtml. */
@Named
@RequestScoped
public class PasswordResetBean {

    @Inject
    private PasswordResetService resets;

    private String email;
    private String token;
    private String password;
    private String confirmation;

    /** Le lien arrive avec ?token=... ; le champ caché du formulaire le renvoie ensuite. */
    @PostConstruct
    void readLink() {
        token = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get("token");
    }

    public String request() {
        FacesContext faces = FacesContext.getCurrentInstance();
        HttpServletRequest request = (HttpServletRequest) faces.getExternalContext().getRequest();
        try {
            resets.request(email, PasswordResetService.resetUrl(request), request.getRemoteAddr());
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
            return null;
        }
        faces.addMessage(null, new FacesMessage(
                "Si un compte existe pour cet e-mail, un lien de réinitialisation valable 30 minutes vient d'être envoyé."));
        email = null;
        return null;
    }

    public String reset() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (!password.equals(confirmation)) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, "Les deux mots de passe sont différents", null));
            return null;
        }
        try {
            resets.reset(token, password);
        } catch (BusinessException e) {
            faces.addMessage(null, new FacesMessage(FacesMessage.SEVERITY_ERROR, e.getMessage(), null));
            return null;
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        faces.addMessage(null, new FacesMessage("Mot de passe modifié. Vous pouvez vous connecter."));
        return "/profile?faces-redirect=true";
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmation() {
        return confirmation;
    }

    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
