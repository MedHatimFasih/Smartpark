package ma.emsi.smartpark.auth.web;

import jakarta.enterprise.context.RequestScoped;
import jakarta.faces.context.FacesContext;
import jakarta.inject.Named;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;

/** Utilisé par le gabarit et le menu : #{sessionBean.loggedIn}, #{sessionBean.hasRole('DRIVER')}. */
@Named
@RequestScoped
public class SessionBean {

    public boolean isLoggedIn() {
        return request().getUserPrincipal() != null;
    }

    public String getEmail() {
        return isLoggedIn() ? request().getUserPrincipal().getName() : "";
    }

    public boolean hasRole(String role) {
        return request().isUserInRole(role);
    }

    public String logout() throws ServletException {
        request().logout();
        FacesContext.getCurrentInstance().getExternalContext().invalidateSession();
        return "/index?faces-redirect=true";
    }

    private HttpServletRequest request() {
        return (HttpServletRequest) FacesContext.getCurrentInstance().getExternalContext().getRequest();
    }
}
