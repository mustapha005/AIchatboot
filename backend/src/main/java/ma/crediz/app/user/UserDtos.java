package ma.crediz.app.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public class UserDtos {

    public record UserDto(Long id, String fullName, String email, Role role, boolean enabled, Instant createdAt) {
        public static UserDto from(User u) {
            return new UserDto(u.getId(), u.getFullName(), u.getEmail(), u.getRole(), u.isEnabled(), u.getCreatedAt());
        }
    }

    public record CreateUserRequest(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, message = "8 caractères minimum") String password,
            @NotNull Role role) {
    }

    public record UpdateUserRequest(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            @NotNull Role role,
            String password) {
    }

    public record StatusRequest(boolean enabled) {
    }
}
