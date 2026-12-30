package ma.crediz.app.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Magasin vectoriel : les embeddings sont persistés en base (table kb_chunks)
 * et chargés en mémoire pour la recherche. La recherche est hybride :
 * similarité cosinus sur les embeddings + score lexical de type TF-IDF
 * (tolérant aux fautes d'orthographe grâce à la normalisation des accents).
 * Sans clé d'embeddings, le mode lexical seul prend le relais.
 */
@Service
public class VectorStoreService {

    private static final Logger log = LoggerFactory.getLogger(VectorStoreService.class);
    private static final double VECTOR_WEIGHT = 0.65;
    private static final double LEXICAL_WEIGHT = 0.35;

    private final KbChunkRepository repository;
    private final EmbeddingClient embeddingClient;
    private final ObjectMapper mapper;

    private volatile List<Entry> index = List.of();
    private volatile Map<String, Integer> docFrequency = Map.of();

    public VectorStoreService(KbChunkRepository repository,
                              EmbeddingClient embeddingClient,
                              ObjectMapper mapper) {
        this.repository = repository;
        this.embeddingClient = embeddingClient;
        this.mapper = mapper;
    }

    /** Recharge l'index en mémoire depuis la base de données. */
    public synchronized void reload() {
        List<KbChunk> chunks = repository.findAll();
        List<Entry> entries = new ArrayList<>(chunks.size());
        Map<String, Integer> frequencies = new HashMap<>();
        for (KbChunk chunk : chunks) {
            double[] embedding = null;
            if (chunk.getEmbeddingJson() != null && !chunk.getEmbeddingJson().isBlank()) {
                try {
                    embedding = mapper.readValue(chunk.getEmbeddingJson(), double[].class);
                } catch (Exception e) {
                    log.warn("Embedding illisible pour le chunk {} : {}", chunk.getId(), e.getMessage());
                }
            }
            Map<String, Integer> termFrequency = new HashMap<>();
            for (String token : TextUtil.tokenize(chunk.getTitle() + " " + chunk.getContent())) {
                termFrequency.merge(token, 1, Integer::sum);
            }
            for (String token : termFrequency.keySet()) {
                frequencies.merge(token, 1, Integer::sum);
            }
            entries.add(new Entry(chunk, embedding, termFrequency));
        }
        this.index = List.copyOf(entries);
        this.docFrequency = Map.copyOf(frequencies);
        log.info("Index RAG rechargé : {} chunks ({} avec embeddings)",
                entries.size(), entries.stream().filter(e -> e.embedding != null).count());
    }

    /**
     * Recherche hybride SANS filtrage d'habilitation.
     * Reservee aux appelants deja restreints par la securite HTTP a un role
     * habilite (console d'administration RAG, role ADMIN).
     */
    public List<Hit> search(String query, int k) {
        return search(query, k, null);
    }

    /**
     * Recherche hybride RESTREINTE aux niveaux de confidentialite autorises.
     *
     * SECURITE (partie 7 / 10.2 du sujet) : le filtrage est applique AVANT le
     * calcul des scores et donc avant toute construction du contexte envoye au
     * LLM. Un fragment non autorise n'est jamais charge dans le prompt : il ne
     * peut donc etre divulgue ni par une injection, ni par une reformulation,
     * ni par une defaillance du modele. C'est un controle d'autorisation
     * deterministe, et non une consigne adressee au modele.
     *
     * @param niveauxAutorises niveaux consultables ; null = aucun filtrage.
     */
    public List<Hit> search(String query, int k, java.util.Set<String> niveauxAutorises) {
        List<Entry> snapshot = index;
        if (niveauxAutorises != null) {
            List<Entry> permis = new ArrayList<>(snapshot.size());
            int refuses = 0;
            for (Entry e : snapshot) {
                if (niveauxAutorises.contains(e.chunk.getClassification())) {
                    permis.add(e);
                } else {
                    refuses++;
                }
            }
            if (refuses > 0 && log.isDebugEnabled()) {
                log.debug("Filtrage RAG : {} fragments ecartes (niveaux autorises : {})",
                        refuses, niveauxAutorises);
            }
            snapshot = permis;
        }
        Map<String, Integer> frequencies = docFrequency;
        int size = snapshot.size();
        if (size == 0) {
            return List.of();
        }

        List<String> queryTokens = TextUtil.tokenize(query);

        double[] queryEmbedding = null;
        boolean hasEmbeddings = snapshot.stream().anyMatch(e -> e.embedding != null);
        if (hasEmbeddings && embeddingClient.isEnabled()) {
            try {
                queryEmbedding = embeddingClient.embed(List.of(query)).get(0);
            } catch (Exception e) {
                log.warn("Embedding de la requête impossible, repli lexical : {}", e.getMessage());
            }
        }

        double[] lexical = new double[size];
        double maxLexical = 0;
        for (int i = 0; i < size; i++) {
            double score = 0;
            Entry entry = snapshot.get(i);
            for (String token : queryTokens) {
                Integer tf = entry.termFrequency.get(token);
                if (tf != null) {
                    int df = frequencies.getOrDefault(token, 1);
                    score += tf * Math.log(1.0 + (double) size / df);
                }
            }
            lexical[i] = score;
            if (score > maxLexical) {
                maxLexical = score;
            }
        }

        double[] combined = new double[size];
        for (int i = 0; i < size; i++) {
            double lexNorm = maxLexical > 0 ? lexical[i] / maxLexical : 0;
            Entry entry = snapshot.get(i);
            if (queryEmbedding != null && entry.embedding != null) {
                combined[i] = VECTOR_WEIGHT * cosine(queryEmbedding, entry.embedding) + LEXICAL_WEIGHT * lexNorm;
            } else {
                combined[i] = lexNorm;
            }
        }

        Integer[] order = new Integer[size];
        for (int i = 0; i < size; i++) {
            order[i] = i;
        }
        Arrays.sort(order, (a, b) -> Double.compare(combined[b], combined[a]));

        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < size && hits.size() < k; i++) {
            int idx = order[i];
            if (combined[idx] > 0.01) {
                hits.add(new Hit(snapshot.get(idx).chunk, combined[idx]));
            }
        }
        if (hits.isEmpty()) {
            for (int i = 0; i < Math.min(k, size); i++) {
                hits.add(new Hit(snapshot.get(i).chunk, 0));
            }
        }
        return hits;
    }

    public int size() {
        return index.size();
    }

    public long embeddedCount() {
        return index.stream().filter(e -> e.embedding != null).count();
    }

    private static double cosine(double[] a, double[] b) {
        int length = Math.min(a.length, b.length);
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return 0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    public record Hit(KbChunk chunk, double score) {
    }

    private static final class Entry {
        final KbChunk chunk;
        final double[] embedding;
        final Map<String, Integer> termFrequency;

        Entry(KbChunk chunk, double[] embedding, Map<String, Integer> termFrequency) {
            this.chunk = chunk;
            this.embedding = embedding;
            this.termFrequency = termFrequency;
        }
    }
}
