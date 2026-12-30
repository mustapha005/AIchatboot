package ma.crediz.app.chat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public class ChatDtos {

    public record MessageDto(Long id, String sender, String content, Instant createdAt) {
        public static MessageDto from(ChatMessage m) {
            return new MessageDto(m.getId(), m.getSender().name(), m.getContent(), m.getCreatedAt());
        }
    }

    /** État du dossier affiché en direct dans le panneau latéral du chat (EF-09/EF-11). */
    public record StateDto(
            Long sessionId,
            String product,
            String productLabel,
            Map<String, String> fields,
            List<String> requiredFields,
            List<String> missingFields,
            String status,
            Long requestId,
            String requestReference) {
    }

    public record ConversationDto(List<MessageDto> messages, StateDto state) {
    }

    public record SendMessageRequest(@NotBlank @Size(max = 4000) String content) {
    }

    public record ChatReply(MessageDto message, StateDto state, boolean submitted) {
    }
}
