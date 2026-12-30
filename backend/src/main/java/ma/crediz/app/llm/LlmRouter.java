package ma.crediz.app.llm;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Sélectionne le fournisseur LLM selon la configuration, avec repli
 * automatique sur l'autre fournisseur s'il est configuré (exigence 7.3).
 */
@Service
public class LlmRouter {

    private final AnthropicClient anthropic;
    private final OpenAiChatClient openai;
    private final String provider;

    public LlmRouter(AnthropicClient anthropic,
                     OpenAiChatClient openai,
                     @Value("${app.llm.provider}") String provider) {
        this.anthropic = anthropic;
        this.openai = openai;
        this.provider = provider;
    }

    public boolean isConfigured() {
        return pick() != null;
    }

    public String providerName() {
        LlmClient client = pick();
        return client == null ? "non configuré" : client.name();
    }

    public String complete(String system, List<LlmMessage> messages) {
        LlmClient client = pick();
        if (client == null) {
            throw new IllegalStateException("Aucun fournisseur LLM configuré");
        }
        return client.complete(system, messages);
    }

    private LlmClient pick() {
        if ("openai".equalsIgnoreCase(provider)) {
            if (openai.isConfigured()) {
                return openai;
            }
            return anthropic.isConfigured() ? anthropic : null;
        }
        if (anthropic.isConfigured()) {
            return anthropic;
        }
        return openai.isConfigured() ? openai : null;
    }
}
