package ma.emsi.smartpark.auth.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.model.BaseEntity;

/** Rôle d'un compte. */
@Entity
@Table(name = "role")
public class Role extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(name = "name", nullable = false, unique = true)
    private RoleName name;

    public RoleName getName() {
        return name;
    }
}
