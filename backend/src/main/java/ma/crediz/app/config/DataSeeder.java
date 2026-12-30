package ma.crediz.app.config;

import ma.crediz.app.user.Role;
import ma.crediz.app.user.User;
import ma.crediz.app.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final PasswordEncoder encoder;
    private final String adminEmail;
    private final String adminPassword;

    public DataSeeder(UserRepository userRepository,
                      PasswordEncoder encoder,
                      @Value("${app.seed.admin-email}") String adminEmail,
                      @Value("${app.seed.admin-password}") String adminPassword) {
        this.userRepository = userRepository;
        this.encoder = encoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }
        create("Administrateur CREDIZ", adminEmail, adminPassword, Role.ADMIN);
        create("Agent SOFAC", "agent@crediz.ma", "Agent@2026", Role.AGENT);
        create("Client Démo", "client@crediz.ma", "Client@2026", Role.CLIENT);
        log.info("Comptes de démonstration créés : {} / agent@crediz.ma / client@crediz.ma", adminEmail);
    }

    private void create(String fullName, String email, String password, Role role) {
        User user = new User();
        user.setFullName(fullName);
        user.setEmail(email.toLowerCase());
        user.setPasswordHash(encoder.encode(password));
        user.setRole(role);
        user.setEnabled(true);
        userRepository.save(user);
    }
}
