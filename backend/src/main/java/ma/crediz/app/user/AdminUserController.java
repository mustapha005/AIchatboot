package ma.crediz.app.user;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import ma.crediz.app.user.UserDtos.CreateUserRequest;
import ma.crediz.app.user.UserDtos.StatusRequest;
import ma.crediz.app.user.UserDtos.UpdateUserRequest;
import ma.crediz.app.user.UserDtos.UserDto;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {

    private final UserRepository repository;
    private final UserService service;

    public AdminUserController(UserRepository repository, UserService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    public List<UserDto> list(@RequestParam(required = false) Role role,
                              @RequestParam(required = false, name = "q") String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        return repository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .filter(u -> role == null || u.getRole() == role)
                .filter(u -> q.isEmpty()
                        || u.getFullName().toLowerCase(Locale.ROOT).contains(q)
                        || u.getEmail().toLowerCase(Locale.ROOT).contains(q))
                .map(UserDto::from)
                .toList();
    }

    @PostMapping
    public UserDto create(@Valid @RequestBody CreateUserRequest request) {
        return UserDto.from(service.create(request));
    }

    @PutMapping("/{id}")
    public UserDto update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return UserDto.from(service.update(id, request));
    }

    @PatchMapping("/{id}/status")
    public UserDto setStatus(Authentication auth, @PathVariable Long id, @RequestBody StatusRequest request) {
        User current = (User) auth.getPrincipal();
        return UserDto.from(service.setEnabled(id, request.enabled(), current));
    }

    @DeleteMapping("/{id}")
    public void delete(Authentication auth, @PathVariable Long id) {
        User current = (User) auth.getPrincipal();
        service.delete(id, current);
    }
}
