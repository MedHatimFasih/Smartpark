package ma.emsi.smartpark.common.web;

import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import ma.emsi.smartpark.common.error.BusinessException;

/** Affiche les résultats et les erreurs métier dans les pages Faces (p:messages / p:growl). */
public final class FacesMessages {

    private FacesMessages() {
    }

    public static void info(String message) {
        add(FacesMessage.SEVERITY_INFO, message);
    }

    /**
     * Erreur métier. validationFailed() garde ouvert le dialogue PrimeFaces qui a lancé l'action
     * (args.validationFailed côté page).
     */
    public static void error(BusinessException error) {
        add(FacesMessage.SEVERITY_ERROR, error.getMessage());
        FacesContext context = FacesContext.getCurrentInstance();
        if (context != null) {
            context.validationFailed();
        }
    }

    /** Avertissement sans bloquer la fermeture du dialogue (ex. paiement refusé : la ligne FAILED s'affiche). */
    public static void warn(String message) {
        add(FacesMessage.SEVERITY_WARN, message);
    }

    private static void add(FacesMessage.Severity severity, String message) {
        FacesContext context = FacesContext.getCurrentInstance();
        if (context != null) {
            context.addMessage(null, new FacesMessage(severity, message, null));
        }
    }
}
