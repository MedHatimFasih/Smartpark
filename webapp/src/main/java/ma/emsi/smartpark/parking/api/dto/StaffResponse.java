package ma.emsi.smartpark.parking.api.dto;

import java.time.LocalDateTime;
import ma.emsi.smartpark.common.api.UserRef;
import ma.emsi.smartpark.parking.model.ParkingStaff;
import ma.emsi.smartpark.parking.model.StaffRole;

/** Affectation renvoyée par l'API. */
public record StaffResponse(long userId, String fullName, String email, StaffRole staffRole, LocalDateTime assignedAt) {

    public static StaffResponse of(ParkingStaff s, UserRef user) {
        return new StaffResponse(s.getUserId(), user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(), s.getStaffRole(), s.getAssignedAt());
    }
}
