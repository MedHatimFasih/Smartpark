package ma.emsi.smartpark.auth.api;

import java.util.List;
import ma.emsi.smartpark.auth.model.User;
import ma.emsi.smartpark.auth.model.Vehicle;
import ma.emsi.smartpark.common.enums.RoleName;
import ma.emsi.smartpark.common.enums.SpotCategory;
import ma.emsi.smartpark.common.error.BusinessException;

/** Corps JSON de l'API de M1. Les entités ne sortent jamais telles quelles (pas d'empreinte de mot de passe). */
public final class ApiDtos {

    private ApiDtos() {
    }

    public record RegisterRequest(String fullName, String email, String password) {
    }

    public record LoginRequest(String email, String password) {
    }

    public record RefreshRequest(String refreshToken) {
    }

    public record ForgotRequest(String email) {
    }

    public record ResetRequest(String token, String password) {
    }

    public record ProfileRequest(String fullName, String phone) {
    }

    public record VehicleRequest(String plate, SpotCategory category, String brand) {
    }

    public record StaffRequest(String fullName, String email, String password, RoleName role) {
    }

    public record UserDto(long id, String email, String fullName, String phone, RoleName role, boolean enabled) {
        static UserDto from(User user) {
            return new UserDto(user.getId(), user.getEmail(), user.getFullName(), user.getPhone(),
                    user.getRole().getName(), user.isEnabled());
        }
    }

    public record VehicleDto(long id, String plate, SpotCategory category, String brand) {
        static VehicleDto from(Vehicle vehicle) {
            return new VehicleDto(vehicle.getId(), vehicle.getPlate(), vehicle.getCategory(), vehicle.getBrand());
        }
    }

    public record MeResponse(UserDto user, List<VehicleDto> vehicles) {
    }

    static <T> T required(T body) {
        if (body == null) {
            throw new BusinessException(400, "VALIDATION", "Corps JSON manquant");
        }
        return body;
    }
}
