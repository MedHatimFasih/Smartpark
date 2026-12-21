package ma.emsi.smartpark.common.web;

import java.io.Serializable;

/** Choix d'un parking dans une liste déroulante (classe à getters pour l'EL). */
public class ParkingOption implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long id;
    private final String name;

    public ParkingOption(long id, String name) {
        this.id = id;
        this.name = name;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
