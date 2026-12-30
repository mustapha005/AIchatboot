package ma.crediz.app.credit;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.Map;

public class RequestDtos {

    public record SummaryDto(
            Long id,
            String reference,
            String product,
            String productLabel,
            long amount,
            int durationMonths,
            String status,
            String statusLabel,
            String clientName,
            Instant createdAt,
            Instant decisionAt) {

        public static SummaryDto from(CreditRequest r) {
            return new SummaryDto(
                    r.getId(),
                    r.getReference(),
                    r.getProduct().name(),
                    r.getProduct().getLabel(),
                    r.getAmount(),
                    r.getDurationMonths(),
                    r.getStatus().name(),
                    r.getStatus().getLabel(),
                    r.getClient().getFullName(),
                    r.getCreatedAt(),
                    r.getDecisionAt());
        }
    }

    public record DetailDto(
            Long id,
            String reference,
            String product,
            String productLabel,
            long amount,
            int durationMonths,
            Long monthlyIncome,
            Long charges,
            String status,
            String statusLabel,
            String clientName,
            String clientAccountEmail,
            Map<String, String> fields,
            String agentName,
            String agentComment,
            Instant createdAt,
            Instant decisionAt,
            Instant executedAt,
            Instant emailSentAt) {

        public static DetailDto from(CreditRequest r, Map<String, String> fields) {
            return new DetailDto(
                    r.getId(),
                    r.getReference(),
                    r.getProduct().name(),
                    r.getProduct().getLabel(),
                    r.getAmount(),
                    r.getDurationMonths(),
                    r.getMonthlyIncome(),
                    r.getCharges(),
                    r.getStatus().name(),
                    r.getStatus().getLabel(),
                    r.getClient().getFullName(),
                    r.getClient().getEmail(),
                    fields,
                    r.getAgent() == null ? null : r.getAgent().getFullName(),
                    r.getAgentComment(),
                    r.getCreatedAt(),
                    r.getDecisionAt(),
                    r.getExecutedAt(),
                    r.getEmailSentAt());
        }
    }

    public record DecisionRequest(@NotNull RequestStatus status, String comment) {
    }
}
