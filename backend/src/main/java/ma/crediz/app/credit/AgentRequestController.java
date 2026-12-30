package ma.crediz.app.credit;

import jakarta.validation.Valid;
import java.util.List;
import ma.crediz.app.common.ApiException;
import ma.crediz.app.credit.RequestDtos.DecisionRequest;
import ma.crediz.app.credit.RequestDtos.DetailDto;
import ma.crediz.app.credit.RequestDtos.SummaryDto;
import ma.crediz.app.user.User;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Espace de traitement des demandes pour les agents SOFAC (workers, EF-18/EF-19).
 */
@RestController
@RequestMapping("/api/agent/requests")
public class AgentRequestController {

    private final CreditRequestRepository repository;
    private final CreditRequestService service;

    public AgentRequestController(CreditRequestRepository repository, CreditRequestService service) {
        this.repository = repository;
        this.service = service;
    }

    @GetMapping
    public List<SummaryDto> list(@RequestParam(required = false) RequestStatus status) {
        List<CreditRequest> requests = status == null
                ? repository.findAllByOrderByCreatedAtDesc()
                : repository.findByStatusOrderByCreatedAtDesc(status);
        return requests.stream().map(SummaryDto::from).toList();
    }

    @GetMapping("/{id}")
    public DetailDto detail(@PathVariable Long id) {
        CreditRequest request = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Demande introuvable"));
        return DetailDto.from(request, service.parseFields(request));
    }

    @PatchMapping("/{id}/decision")
    public DetailDto decide(Authentication auth, @PathVariable Long id,
                            @Valid @RequestBody DecisionRequest body) {
        User agent = (User) auth.getPrincipal();
        CreditRequest request = service.decide(agent, id, body.status(), body.comment());
        return DetailDto.from(request, service.parseFields(request));
    }
}
