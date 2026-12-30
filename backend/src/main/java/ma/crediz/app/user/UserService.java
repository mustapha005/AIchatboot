package ma.crediz.app.user;

import ma.crediz.app.chat.ChatSessionRepository;
import ma.crediz.app.common.ApiException;
import ma.crediz.app.credit.CreditRequestRepository;
import ma.crediz.app.user.UserDtos.CreateUserRequest;
import ma.crediz.app.user.UserDtos.UpdateUserRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository repository;
    private final PasswordEncoder encoder;
    private final CreditRequestRepository creditRequestRepository;
    private final ChatSessionRepository chatSessionRepository;

    public UserService(UserRepository repository,
                       PasswordEncoder encoder,
                       CreditRequestRepository creditRequestRepository,
                       ChatSessionRepository chatSessionRepository) {
        this.repository = repository;
        this.encoder = encoder;
        this.creditRequestRepository = creditRequestRepository;
        this.chatSessionRepository = chatSessionRepository;
    }

    @Transactional
    public User create(CreateUserRequest request) {
        if (repository.existsByEmailIgnoreCase(request.email())) {
            throw ApiException.badRequest("Un compte existe déjà avec cet e-mail.");
        }
        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(request.email().trim().toLowerCase());
        user.setPasswordHash(encoder.encode(request.password()));
        user.setRole(request.role());
        user.setEnabled(true);
        return repository.save(user);
    }

    @Transactional
    public User update(Long id, UpdateUserRequest request) {
        User user = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable"));
        String newEmail = request.email().trim().toLowerCase();
        if (!newEmail.equalsIgnoreCase(user.getEmail()) && repository.existsByEmailIgnoreCase(newEmail)) {
            throw ApiException.badRequest("Un compte existe déjà avec cet e-mail.");
        }
        if (user.getRole() == Role.ADMIN && request.role() != Role.ADMIN && lastEnabledAdmin(user)) {
            throw ApiException.badRequest("Impossible de retirer le rôle du dernier administrateur actif.");
        }
        user.setFullName(request.fullName().trim());
        user.setEmail(newEmail);
        user.setRole(request.role());
        if (request.password() != null && !request.password().isBlank()) {
            if (request.password().length() < 8) {
                throw ApiException.badRequest("Le mot de passe doit contenir au moins 8 caractères.");
            }
            user.setPasswordHash(encoder.encode(request.password()));
        }
        return repository.save(user);
    }

    @Transactional
    public User setEnabled(Long id, boolean enabled, User current) {
        if (id.equals(current.getId()) && !enabled) {
            throw ApiException.badRequest("Vous ne pouvez pas désactiver votre propre compte.");
        }
        User user = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable"));
        if (!enabled && user.getRole() == Role.ADMIN && lastEnabledAdmin(user)) {
            throw ApiException.badRequest("Impossible de désactiver le dernier administrateur actif.");
        }
        user.setEnabled(enabled);
        return repository.save(user);
    }

    @Transactional
    public void delete(Long id, User current) {
        if (id.equals(current.getId())) {
            throw ApiException.badRequest("Vous ne pouvez pas supprimer votre propre compte.");
        }
        User user = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Utilisateur introuvable"));
        if (user.getRole() == Role.ADMIN && lastEnabledAdmin(user)) {
            throw ApiException.badRequest("Impossible de supprimer le dernier administrateur actif.");
        }
        if (creditRequestRepository.existsByClientId(id) || chatSessionRepository.existsByUserId(id)) {
            throw ApiException.badRequest(
                    "Ce compte est lié à des demandes ou conversations existantes : désactivez-le plutôt que de le supprimer.");
        }
        repository.delete(user);
    }

    private boolean lastEnabledAdmin(User user) {
        return user.isEnabled() && repository.countByRoleAndEnabled(Role.ADMIN, true) <= 1;
    }
}
