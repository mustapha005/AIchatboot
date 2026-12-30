package ma.crediz.app.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import ma.crediz.app.rag.TextUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Client compatible OpenAI (/chat/completions). Fonctionne avec OpenAI,
 * mais aussi avec tout serveur compatible (Ollama, vLLM, etc.) via base-url.
 */
@Service
public class OpenAiChatClient implements LlmClient {

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public OpenAiChatClient(@Value("${app.llm.openai.base-url}") String baseUrl,
                            @Value("${app.llm.openai.api-key}") String apiKey,
                            @Value("${app.llm.openai.model}") String model,
                            ObjectMapper mapper) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;
    }

    @Override
    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String name() {
        return "openai (" + model + ")";
    }

    private static final int MAX_ATTEMPTS = 3;

    @Override
    public String complete(String system, List<LlmMessage> messages) {
        IllegalStateException lastError = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                return attemptComplete(system, messages);
            } catch (RetryableException e) {
                lastError = e;
                if (attempt < MAX_ATTEMPTS) {
                    sleepBeforeRetry(attempt);
                }
            } catch (IllegalStateException e) {
                throw e;
            }
        }
        throw lastError;
    }

    private void sleepBeforeRetry(int attempt) {
        try {
            Thread.sleep(500L * attempt);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appel OpenAI interrompu", ie);
        }
    }

    private String attemptComplete(String system, List<LlmMessage> messages) {
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("model", model);
            body.put("temperature", 0.2);
            body.putObject("response_format").put("type", "json_object");
            ArrayNode array = body.putArray("messages");
            ObjectNode systemNode = array.addObject();
            systemNode.put("role", "system");
            systemNode.put("content", system);
            for (LlmMessage message : messages) {
                ObjectNode node = array.addObject();
                node.put("role", message.role());
                node.put("content", message.content());
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(90))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 503 || response.statusCode() == 429) {
                throw new RetryableException("API OpenAI " + response.statusCode()
                        + " : " + TextUtil.truncate(response.body(), 400));
            }
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("API OpenAI " + response.statusCode()
                        + " : " + TextUtil.truncate(response.body(), 400));
            }
            JsonNode root = mapper.readTree(response.body());
            String text = root.path("choices").path(0).path("message").path("content").asText("");
            if (text.isBlank()) {
                throw new IllegalStateException("Réponse vide du modèle OpenAI");
            }
            return text;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appel OpenAI interrompu", e);
        } catch (IllegalStateException e) {
            throw e;
        } catch (IOException e) {
            throw new RetryableException("Appel OpenAI en échec (réseau) : " + e.getMessage());
        } catch (Exception e) {
            throw new IllegalStateException("Appel OpenAI en échec : " + e.getMessage(), e);
        }
    }

    private static final class RetryableException extends IllegalStateException {
        RetryableException(String message) {
            super(message);
        }
    }
}
