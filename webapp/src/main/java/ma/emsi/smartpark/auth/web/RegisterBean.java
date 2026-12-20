package ma.emsi.smartpark.auth.web;

import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import ma.emsi.smartpark.auth.service.RegistrationService;
import ma.emsi.smartpark.common.error.BusinessException;

/** Formulaire de la page register.xhtml. */
@Named
@RequestScoped
public class RegisterBean {

    @Inject
    private RegistrationService registration;

    private String fullName;
    private String email;
    private String password;
    private String confirmation;

    public String register() {
        FacesContext faces = FacesContext.getCurrentInstance();
        if (!password.equals(confirmation)) {
            faces.addMessage(null, error("Les deux mots de passe sont différents"));
            return null;
        }
        try {
            registration.registerDriver(fullName, email, password);
        } catch (BusinessException e) {
            faces.addMessage(null, error(e.getMessage()));
            return null;
        }
        faces.getExternalContext().getFlash().setKeepMessages(true);
        faces.addMessage(null, new FacesMessage("Compte créé. Vous pouvez vous connecter."));
        // Page protégée : Jakarta Security affiche le formulaire de connexion puis y revient
        return "/profile?faces-redirect=true";
    }

    private static FacesMessage error(String text) {
        return new FacesMessage(FacesMessage.SEVERITY_ERROR, text, null);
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

    public String getConfirmation() {
        return confirmation;
    }

    public void setConfirmation(String confirmation) {
        this.confirmation = confirmation;
    }
}
