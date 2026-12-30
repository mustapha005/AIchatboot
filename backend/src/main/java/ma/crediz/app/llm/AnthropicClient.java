package ma.crediz.app.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import ma.crediz.app.rag.TextUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Client de l'API Anthropic Messages (Claude). */
@Service
public class AnthropicClient implements LlmClient {

    private static final String ENDPOINT = "https://api.anthropic.com/v1/messages";

    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public AnthropicClient(@Value("${app.llm.anthropic.api-key}") String apiKey,
                           @Value("${app.llm.anthropic.model}") String model,
                           ObjectMapper mapper) {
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
        return "anthropic (" + model + ")";
    }

    @Override
    public String complete(String system, List<LlmMessage> messages) {
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("model", model);
            body.put("max_tokens", 1500);
            body.put("system", system);
            ArrayNode array = body.putArray("messages");
            for (LlmMessage message : messages) {
                ObjectNode node = array.addObject();
                node.put("role", message.role());
                node.put("content", message.content());
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(ENDPOINT))
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", "2023-06-01")
                    .header("content-type", "application/json")
                    .timeout(Duration.ofSeconds(90))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("API Anthropic " + response.statusCode()
                        + " : " + TextUtil.truncate(response.body(), 400));
            }
            JsonNode content = mapper.readTree(response.body()).path("content");
            StringBuilder text = new StringBuilder();
            for (JsonNode block : content) {
                if ("text".equals(block.path("type").asText())) {
                    text.append(block.path("text").asText());
                }
            }
            if (text.length() == 0) {
                throw new IllegalStateException("Réponse vide du modèle Anthropic");
            }
            return text.toString();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appel Anthropic interrompu", e);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Appel Anthropic en échec : " + e.getMessage(), e);
        }
    }
}
