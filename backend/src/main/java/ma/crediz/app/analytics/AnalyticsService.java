package ma.crediz.app.analytics;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.crediz.app.catalog.ProductType;
import ma.crediz.app.chat.ChatMessage;
import ma.crediz.app.chat.ChatMessageRepository;
import ma.crediz.app.chat.ChatSessionRepository;
import ma.crediz.app.credit.CreditRequest;
import ma.crediz.app.credit.CreditRequestRepository;
import ma.crediz.app.credit.RequestDtos.SummaryDto;
import ma.crediz.app.credit.RequestStatus;
import ma.crediz.app.user.Role;
import ma.crediz.app.user.UserRepository;
import org.springframework.stereotype.Service;

/**
 * Agrégats partagés entre le tableau de bord administrateur (volumes,
 * répartitions, taux d'acceptation, activité du chat, comptes) et le
 * tableau de bord agent SOFAC (mêmes agrégats "demandes" et "chat", sans
 * les statistiques de comptes qui ne concernent que l'administrateur).
 */
@Service
public class AnalyticsService {

    private static final ZoneId ZONE = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM");

    private final UserRepository userRepository;
    private final CreditRequestRepository requestRepository;
    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;

    public AnalyticsService(UserRepository userRepository,
                            CreditRequestRepository requestRepository,
                            ChatSessionRepository sessionRepository,
                            ChatMessageRepository messageRepository) {
        this.userRepository = userRepository;
        this.requestRepository = requestRepository;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
    }

    public Map<String, Object> users() {
        Map<String, Object> users = new LinkedHashMap<>();
        users.put("total", userRepository.count());
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (Role role : Role.values()) {
            byRole.put(role.name(), userRepository.countByRole(role));
        }
        users.put("byRole", byRole);
        users.put("active", userRepository.countByEnabled(true));
        users.put("disabled", userRepository.countByEnabled(false));
        return users;
    }

    public Map<String, Object> requests() {
        List<CreditRequest> all = requestRepository.findAllByOrderByCreatedAtDesc();
        Map<String, Object> requests = new LinkedHashMap<>();
        requests.put("total", all.size());

        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (RequestStatus status : RequestStatus.values()) {
            byStatus.put(status.name(), all.stream().filter(r -> r.getStatus() == status).count());
        }
        requests.put("byStatus", byStatus);

        List<Map<String, Object>> byProduct = new ArrayList<>();
        for (ProductType product : ProductType.values()) {
            List<CreditRequest> subset = all.stream().filter(r -> r.getProduct() == product).toList();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", product.name());
            item.put("label", product.getLabel());
            item.put("count", subset.size());
            long totalAmount = subset.stream().mapToLong(CreditRequest::getAmount).sum();
            item.put("totalAmount", totalAmount);
            item.put("avgAmount", subset.isEmpty() ? 0 : Math.round((double) totalAmount / subset.size()));
            byProduct.add(item);
        }
        requests.put("byProduct", byProduct);

        Map<String, Long> monthCounts = new LinkedHashMap<>();
        YearMonth now = YearMonth.now(ZONE);
        for (int i = 5; i >= 0; i--) {
            monthCounts.put(now.minusMonths(i).format(MONTH), 0L);
        }
        for (CreditRequest request : all) {
            String key = YearMonth.from(request.getCreatedAt().atZone(ZONE)).format(MONTH);
            monthCounts.computeIfPresent(key, (k, v) -> v + 1);
        }
        List<Map<String, Object>> byMonth = new ArrayList<>();
        for (Map.Entry<String, Long> entry : monthCounts.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("month", entry.getKey());
            item.put("count", entry.getValue());
            byMonth.add(item);
        }
        requests.put("byMonth", byMonth);

        long approved = byStatus.get(RequestStatus.APPROVED.name());
        long executed = byStatus.get(RequestStatus.EXECUTED.name());
        long rejected = byStatus.get(RequestStatus.REJECTED.name());
        long decided = approved + executed + rejected;
        requests.put("approvalRate", decided == 0 ? 0 : Math.round((approved + executed) * 100.0 / decided));
        requests.put("totalApprovedAmount", all.stream()
                .filter(r -> r.getStatus() == RequestStatus.APPROVED || r.getStatus() == RequestStatus.EXECUTED)
                .mapToLong(CreditRequest::getAmount).sum());

        requests.put("recent", all.stream().limit(5).map(SummaryDto::from).toList());
        return requests;
    }

    public Map<String, Object> chat() {
        Map<String, Object> chat = new LinkedHashMap<>();
        chat.put("sessions", sessionRepository.count());
        chat.put("messages", messageRepository.count());
        Map<String, Long> dayCounts = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(ZONE);
        for (int i = 13; i >= 0; i--) {
            dayCounts.put(today.minusDays(i).format(DAY), 0L);
        }
        Instant since = Instant.now().minus(15, ChronoUnit.DAYS);
        for (ChatMessage message : messageRepository.findByCreatedAtAfter(since)) {
            String key = LocalDate.ofInstant(message.getCreatedAt(), ZONE).format(DAY);
            dayCounts.computeIfPresent(key, (k, v) -> v + 1);
        }
        List<Map<String, Object>> perDay = new ArrayList<>();
        for (Map.Entry<String, Long> entry : dayCounts.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("day", entry.getKey());
            item.put("count", entry.getValue());
            perDay.add(item);
        }
        chat.put("perDay", perDay);
        return chat;
    }
}
