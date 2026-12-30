package ma.crediz.app.rag;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ma.crediz.app.llm.LlmRouter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Administration de la base de connaissances RAG (statistiques, réindexation, test de recherche). */
@RestController
@RequestMapping("/api/admin/rag")
public class RagAdminController {

    private final KbChunkRepository repository;
    private final IngestionService ingestionService;
    private final VectorStoreService vectorStore;
    private final EmbeddingClient embeddingClient;
    private final LlmRouter llmRouter;

    public RagAdminController(KbChunkRepository repository,
                              IngestionService ingestionService,
                              VectorStoreService vectorStore,
                              EmbeddingClient embeddingClient,
                              LlmRouter llmRouter) {
        this.repository = repository;
        this.ingestionService = ingestionService;
        this.vectorStore = vectorStore;
        this.embeddingClient = embeddingClient;
        this.llmRouter = llmRouter;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        long documents = repository.findAll().stream().map(KbChunk::getDocName).distinct().count();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chunks", vectorStore.size());
        out.put("documents", documents);
        out.put("embeddedChunks", vectorStore.embeddedCount());
        out.put("chunksConfidentiels",
                repository.findAll().stream().filter(KbChunk::estConfidentiel).count());
        out.put("embeddingsEnabled", embeddingClient.isEnabled());
        out.put("embeddings", embeddingClient.description());
        out.put("llmConfigured", llmRouter.isConfigured());
        out.put("llmProvider", llmRouter.providerName());
        return out;
    }

    @PostMapping("/reindex")
    public Map<String, Object> reindex() {
        return ingestionService.reindex();
    }

    @PostMapping("/search")
    public List<Map<String, Object>> search(@Valid @RequestBody SearchRequest request) {
        List<VectorStoreService.Hit> hits = vectorStore.search(request.query(), 5);
        List<Map<String, Object>> out = new ArrayList<>();
        for (VectorStoreService.Hit hit : hits) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("title", hit.chunk().getTitle());
            item.put("doc", hit.chunk().getDocName());
            item.put("classification", hit.chunk().getClassification());
            item.put("score", Math.round(hit.score() * 1000.0) / 1000.0);
            item.put("excerpt", TextUtil.truncate(hit.chunk().getContent(), 320));
            out.add(item);
        }
        return out;
    }

    public record SearchRequest(@NotBlank String query) {
    }
}
