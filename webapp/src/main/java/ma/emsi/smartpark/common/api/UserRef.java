package ma.emsi.smartpark.common.api;

import java.io.Serializable;

/**
 * Nom d'un utilisateur, pour l'affichage (personnel d'un parking, auteur d'un changement).
 * Classe à getters (et non record) : lisible par l'EL des pages Faces et par JSON-B.
 */
public class UserRef implements Serializable {

    private static final long serialVersionUID = 1L;

    private long id;
    private String fullName;
    private String email;

    public UserRef() {
    }

    public UserRef(long id, String fullName, String email) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
    }

    /** Lit une ligne [id, full_name, email] d'une requête SQL. */
    public static UserRef fromRow(Object[] row) {
        return new UserRef(((Number) row[0]).longValue(), (String) row[1], (String) row[2]);
    }

    public long getId() {
        return id;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }
}
