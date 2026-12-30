package ma.crediz.app.chat;

import jakarta.validation.Valid;
import ma.crediz.app.chat.ChatDtos.ChatReply;
import ma.crediz.app.chat.ChatDtos.ConversationDto;
import ma.crediz.app.chat.ChatDtos.SendMessageRequest;
import ma.crediz.app.user.User;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatOrchestrator orchestrator;

    public ChatController(ChatOrchestrator orchestrator) {
        this.orchestrator = orchestrator;
    }

    /** Conversation active (créée avec le message d'accueil si nécessaire, EF-01). */
    @GetMapping("/current")
    public ConversationDto current(Authentication auth) {
        return orchestrator.getConversation((User) auth.getPrincipal());
    }

    @PostMapping("/messages")
    public ChatReply send(Authentication auth, @Valid @RequestBody SendMessageRequest body) {
        return orchestrator.handleUserMessage((User) auth.getPrincipal(), body.content());
    }

    /** Archive la conversation en cours et en démarre une nouvelle. */
    @PostMapping("/reset")
    public ConversationDto reset(Authentication auth) {
        return orchestrator.reset((User) auth.getPrincipal());
    }
}
