package ma.crediz.app.credit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.crediz.app.catalog.FieldCatalog;
import ma.crediz.app.catalog.ProductType;
import ma.crediz.app.common.ApiException;
import ma.crediz.app.mail.MailService;
import ma.crediz.app.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreditRequestService {

    private final CreditRequestRepository repository;
    private final MailService mailService;
    private final FieldCatalog fieldCatalog;
    private final ObjectMapper mapper;

    public CreditRequestService(CreditRequestRepository repository,
                                MailService mailService,
                                FieldCatalog fieldCatalog,
                                ObjectMapper mapper) {
        this.repository = repository;
        this.mailService = mailService;
        this.fieldCatalog = fieldCatalog;
        this.mapper = mapper;
    }

    /**
     * Création de la demande (EF-16) avec référence unique, puis envoi de
     * l'e-mail de confirmation avec la liste des justificatifs (EF-17).
     */
    @Transactional
    public CreditRequest submit(User client, ProductType product, Map<String, String> state) {
        CreditRequest request = new CreditRequest();
        request.setClient(client);
        request.setProduct(product);
        request.setAmount(parseLongSafe(state.get("montant")));
        request.setDurationMonths((int) parseLongSafe(state.get("duree")));
        request.setMonthlyIncome(parseLongOrNull(state.get("revenuMensuel")));
        request.setCharges(parseLongOrNull(state.get("charges")));
        request.setStatus(RequestStatus.SUBMITTED);
        try {
            request.setFieldsJson(mapper.writeValueAsString(state));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Impossible de sérialiser le dossier", e);
        }
        repository.save(request);
        request.setReference(String.format("CRZ-%d-%05d", Year.now().getValue(), request.getId()));
        repository.save(request);

        String clientName = fullNameFromState(state, client);
        List<String> documents = fieldCatalog.documentsFor(state.get("categoriePro"), product);
        String email = state.getOrDefault("email", client.getEmail());
        mailService.sendSubmissionEmail(email, clientName, request, documents);
        request.setEmailSentAt(Instant.now());
        return repository.save(request);
    }

    /** Traitement par l'agent SOFAC (EF-19/EF-20/EF-21) + notification client. */
    @Transactional
    public CreditRequest decide(User agent, Long id, RequestStatus status, String comment) {
        CreditRequest request = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Demande introuvable"));
        if (status == RequestStatus.SUBMITTED) {
            throw ApiException.badRequest("Statut cible invalide.");
        }
        if (status == RequestStatus.EXECUTED && request.getStatus() != RequestStatus.APPROVED) {
            throw ApiException.badRequest(
                    "La confirmation finale d'exécution n'est possible que pour une demande déjà validée (EF-21).");
        }
        request.setStatus(status);
        request.setAgent(agent);
        if (comment != null && !comment.isBlank()) {
            request.setAgentComment(comment.trim());
        }
        if (status == RequestStatus.APPROVED || status == RequestStatus.REJECTED) {
            request.setDecisionAt(Instant.now());
        }
        if (status == RequestStatus.EXECUTED) {
            request.setExecutedAt(Instant.now());
        }
        repository.save(request);
        notifyClient(request, comment);
        request.setEmailSentAt(Instant.now());
        return repository.save(request);
    }

    @Transactional
    public CreditRequest cancelByClient(User client, Long id) {
        CreditRequest request = repository.findById(id)
                .filter(r -> r.getClient().getId().equals(client.getId()))
                .orElseThrow(() -> ApiException.notFound("Demande introuvable"));
        if (request.getStatus() != RequestStatus.SUBMITTED) {
            throw ApiException.badRequest("Seule une demande encore au statut « Soumise » peut être annulée.");
        }
        request.setStatus(RequestStatus.CANCELLED);
        repository.save(request);
        notifyClient(request, "Annulation effectuée à votre demande.");
        request.setEmailSentAt(Instant.now());
        return repository.save(request);
    }

    public Map<String, String> parseFields(CreditRequest request) {
        if (request.getFieldsJson() == null || request.getFieldsJson().isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return mapper.readValue(request.getFieldsJson(), new TypeReference<LinkedHashMap<String, String>>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    private void notifyClient(CreditRequest request, String comment) {
        Map<String, String> state = parseFields(request);
        String email = state.getOrDefault("email", request.getClient().getEmail());
        String name = fullNameFromState(state, request.getClient());
        mailService.sendStatusEmail(email, name, request, comment);
    }

    private String fullNameFromState(Map<String, String> state, User client) {
        String prenom = state.get("prenom");
        String nom = state.get("nom");
        if (prenom != null && nom != null) {
            return prenom + " " + nom;
        }
        return client.getFullName();
    }

    private long parseLongSafe(String value) {
        if (value == null) {
            return 0L;
        }
        String digits = value.replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 15) {
            return 0L;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    /** Comme parseLongSafe, mais renvoie null (plutôt que 0) si la valeur est absente : ces champs
     * sont désormais optionnels et un "0 DH" affiché à l'agent laisserait croire à une vraie saisie. */
    private Long parseLongOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        long parsed = parseLongSafe(value);
        return parsed == 0L ? null : parsed;
    }
}
