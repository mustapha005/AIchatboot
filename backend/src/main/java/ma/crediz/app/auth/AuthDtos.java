package ma.crediz.app.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import ma.crediz.app.user.UserDtos.UserDto;

public class AuthDtos {

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record AuthResponse(String token, UserDto user) {
    }
}
