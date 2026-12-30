package ma.crediz.app.credit;

import java.util.List;
import ma.crediz.app.common.ApiException;
import ma.crediz.app.credit.RequestDtos.DetailDto;
import ma.crediz.app.credit.RequestDtos.SummaryDto;
import ma.crediz.app.user.User;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/client/requests")
public class ClientRequestController {

    private final CreditRequestRepository repository;
    private final CreditRequestService service;

    public ClientRequestController(CreditRequestRepository repository, CreditRequestService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    public List<SummaryDto> list(Authentication auth) {
        User user = (User) auth.getPrincipal();
        return repository.findByClientIdOrderByCreatedAtDesc(user.getId())
                .stream().map(SummaryDto::from).toList();
    }

    @GetMapping("/{id}")
    public DetailDto detail(Authentication auth, @PathVariable Long id) {
        User user = (User) auth.getPrincipal();
        CreditRequest request = repository.findById(id)
                .filter(r -> r.getClient().getId().equals(user.getId()))
                .orElseThrow(() -> ApiException.notFound("Demande introuvable"));
        return DetailDto.from(request, service.parseFields(request));
    }

    @PostMapping("/{id}/cancel")
    public DetailDto cancel(Authentication auth, @PathVariable Long id) {
        User user = (User) auth.getPrincipal();
        CreditRequest request = service.cancelByClient(user, id);
        return DetailDto.from(request, service.parseFields(request));
    }
}
