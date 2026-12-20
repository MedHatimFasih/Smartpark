package ma.emsi.smartpark.auth.web;

import jakarta.annotation.PostConstruct;
import jakarta.faces.application.FacesMessage;
import jakarta.faces.context.FacesContext;
import jakarta.faces.view.ViewScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import java.io.Serializable;
import java.util.List;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.model.Vehicle;
import ma.emsi.smartpark.auth.service.ProfileService;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;
import ma.emsi.smartpark.contract.UserContext;

/** Page profile.xhtml. La liste reste la même entre l'affichage et le clic, donc « Supprimer » vise la bonne ligne. */
@Named
@ViewScoped
public class ProfileBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @Inject
    private ProfileService profile;

    @Inject
    private UserContext userContext;

    private String fullName;
    private String phone;
    private List<Vehicle> vehicles;
    private String plate;
    private SpotCategory category = SpotCategory.STANDARD;
    private String brand;

    @PostConstruct
    void load() {
        User user = profile.find(userContext.currentUserId());
        fullName = user.getFullName();
        phone = user.getPhone();
        vehicles = profile.vehicles(user.getId());
    }

    public String save() {
        return run(() -> profile.update(userContext.currentUserId(), fullName, phone), "Profil enregistré");
    }

    public String addVehicle() {
        return run(() -> profile.addVehicle(userContext.currentUserId(), plate, category, brand), "Véhicule ajouté");
    }

    public String removeVehicle(long vehicleId) {
        return run(() -> profile.removeVehicle(userContext.currentUserId(), vehicleId), "Véhicule supprimé");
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
        return "/profile?faces-redirect=true";
    }

    public SpotCategory[] getCategories() {
        return SpotCategory.values();
    }

    public List<Vehicle> getVehicles() {
        return vehicles;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPlate() {
        return plate;
    }

    public void setPlate(String plate) {
        this.plate = plate;
    }

    public SpotCategory getCategory() {
        return category;
    }

    public void setCategory(SpotCategory category) {
        this.category = category;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }
}
