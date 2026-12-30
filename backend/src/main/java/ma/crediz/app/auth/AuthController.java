package ma.crediz.app.auth;

import jakarta.validation.Valid;
import ma.crediz.app.auth.AuthDtos.AuthResponse;
import ma.crediz.app.auth.AuthDtos.LoginRequest;
import ma.crediz.app.common.ApiException;
import ma.crediz.app.user.User;
import ma.crediz.app.user.UserDtos.UserDto;
import ma.crediz.app.user.UserRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder encoder;
    private final JwtService jwtService;

    public AuthController(UserRepository userRepository, PasswordEncoder encoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.encoder = encoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.unauthorized("E-mail ou mot de passe incorrect."));
        if (!encoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("E-mail ou mot de passe incorrect.");
        }
        if (!user.isEnabled()) {
            throw ApiException.forbidden("Compte désactivé. Contactez un administrateur.");
        }
        return new AuthResponse(jwtService.generateToken(user), UserDto.from(user));
    }

    @GetMapping("/me")
    public UserDto me(Authentication authentication) {
        return UserDto.from((User) authentication.getPrincipal());
    }
}
