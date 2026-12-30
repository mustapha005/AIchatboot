package ma.crediz.app.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Client d'embeddings compatible OpenAI (/embeddings). Fonctionne avec OpenAI
 * ou tout serveur compatible (ex. Ollama) via base-url. Se désactive
 * automatiquement sans clé API : la recherche passe alors en mode lexical.
 */
@Service
public class OpenAiEmbeddingClient implements EmbeddingClient {

    private final String provider;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final ObjectMapper mapper;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public OpenAiEmbeddingClient(@Value("${app.embeddings.provider}") String provider,
                                 @Value("${app.embeddings.base-url}") String baseUrl,
                                 @Value("${app.embeddings.api-key}") String apiKey,
                                 @Value("${app.embeddings.model}") String model,
                                 ObjectMapper mapper) {
        this.provider = provider;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.mapper = mapper;
    }

    @Override
    public boolean isEnabled() {
        return !"none".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isBlank();
    }

    @Override
    public String description() {
        return isEnabled() ? model : "désactivé (mode lexical)";
    }

    @Override
    public List<double[]> embed(List<String> texts) {
        try {
            ObjectNode body = mapper.createObjectNode();
            body.put("model", model);
            ArrayNode input = body.putArray("input");
            for (String text : texts) {
                input.add(text);
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/embeddings"))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(60))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IllegalStateException("API embeddings " + response.statusCode()
                        + " : " + TextUtil.truncate(response.body(), 400));
            }
            JsonNode data = mapper.readTree(response.body()).path("data");
            List<double[]> vectors = new ArrayList<>();
            for (JsonNode item : data) {
                JsonNode embedding = item.path("embedding");
                double[] vector = new double[embedding.size()];
                for (int i = 0; i < embedding.size(); i++) {
                    vector[i] = embedding.get(i).asDouble();
                }
                vectors.add(vector);
            }
            if (vectors.size() != texts.size()) {
                throw new IllegalStateException("Nombre d'embeddings inattendu : " + vectors.size());
            }
            return vectors;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Appel embeddings interrompu", e);
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Appel embeddings en échec : " + e.getMessage(), e);
        }
    }
}
