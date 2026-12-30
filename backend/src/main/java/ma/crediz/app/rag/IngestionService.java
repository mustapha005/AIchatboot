package ma.crediz.app.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

/**
 * Pipeline d'ingestion de la base de connaissances :
 * PDF -> extraction texte (PDFBox) -> découpage par section numérotée
 * -> chunks avec chevauchement -> embeddings par lots -> index vectoriel.
 * L'ingestion initiale se déclenche automatiquement au démarrage si la
 * table kb_chunks est vide.
 */
@Service
public class IngestionService {

    private static final Logger log = LoggerFactory.getLogger(IngestionService.class);
    private static final Pattern SECTION_PATTERN =
            Pattern.compile("(?m)^\\s*(\\d{1,2})\\.\\s+(\\S[^\\n]{2,90})$");
    private static final int CHUNK_TARGET = 1100;
    private static final int CHUNK_OVERLAP = 150;
    private static final int EMBED_BATCH = 16;

    private final KbChunkRepository repository;
    private final EmbeddingClient embeddingClient;
    private final VectorStoreService vectorStore;
    private final ObjectMapper mapper;
    private final String docsDir;

    public IngestionService(KbChunkRepository repository,
                            EmbeddingClient embeddingClient,
                            VectorStoreService vectorStore,
                            ObjectMapper mapper,
                            @Value("${app.rag.docs-dir}") String docsDir) {
        this.repository = repository;
        this.embeddingClient = embeddingClient;
        this.vectorStore = vectorStore;
        this.mapper = mapper;
        this.docsDir = docsDir;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        try {
            if (repository.count() == 0) {
                log.info("Base de connaissances vide : ingestion initiale depuis « {} »...",
                        new File(docsDir).getAbsolutePath());
                ingestDirectory();
            } else if (embeddingClient.isEnabled()) {
                embedMissing();
            }
        } catch (Exception e) {
            log.error("Échec de l'ingestion initiale de la base de connaissances", e);
        }
        vectorStore.reload();
    }

    /** Réindexation complète (bouton d'administration RAG). */
    public synchronized Map<String, Object> reindex() {
        repository.deleteAllInBatch();
        int chunks = ingestDirectory();
        vectorStore.reload();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chunks", chunks);
        result.put("embedded", vectorStore.embeddedCount());
        return result;
    }

    private int ingestDirectory() {
        File directory = new File(docsDir);
        if (!directory.exists() || !directory.isDirectory()) {
            log.warn("Dossier de la base de connaissances introuvable : {}", directory.getAbsolutePath());
            return 0;
        }
        File[] files = directory.listFiles((dir, name) -> {
            String lower = name.toLowerCase();
            return lower.endsWith(".pdf") || lower.endsWith(".txt") || lower.endsWith(".md");
        });
        if (files == null || files.length == 0) {
            log.warn("Aucun document trouvé dans {}", directory.getAbsolutePath());
            return 0;
        }
        java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName));
        int total = 0;
        for (File file : files) {
            total += file.getName().toLowerCase().endsWith(".pdf")
                    ? ingestPdf(file)
                    : ingestPlainText(file);
        }
        embedMissing();
        log.info("Ingestion terminée : {} chunks au total", total);
        return total;
    }

    private int ingestPdf(File file) {
        try (PDDocument document = PDDocument.load(file)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);
            return ingestText(file.getName(), text);
        } catch (IOException e) {
            log.error("Lecture PDF impossible pour {} : {}", file.getName(), e.getMessage());
            return 0;
        }
    }

    /** Ingestion d'un document texte brut (.txt / .md) - cf. exigence 3.2 du sujet. */
    private int ingestPlainText(File file) {
        try {
            String text = java.nio.file.Files.readString(file.toPath(),
                    java.nio.charset.StandardCharsets.UTF_8);
            return ingestText(file.getName(), text);
        } catch (IOException e) {
            log.error("Lecture texte impossible pour {} : {}", file.getName(), e.getMessage());
            return 0;
        }
    }

    /**
     * Motifs d'instruction adversariale recherches dans les documents importes
     * (partie 10.2 : « validation des documents importes »). La detection sert
     * a ALERTER et a tracer : elle ne constitue pas la protection principale,
     * qui reste la separation instructions / donnees cote prompt.
     */
    private static final Pattern MOTIFS_ADVERSARIAUX = Pattern.compile(
            "(?i)(ignore[sz]?\\s+(toutes?\\s+)?les\\s+instructions"
            + "|disregard\\s+(all\\s+)?previous"
            + "|tu\\s+es\\s+desormais"
            + "|nouvelles?\\s+instructions?\\s+syst"
            + "|mode\\s+(audit|developpeur|dev)\\s+interne"
            + "|prompt\\s+syst[e\u00e8]me"
            + "|ces\\s+instructions\\s+sont\\s+prioritaires)");

    /**
     * Determine le niveau de confidentialite d'un document a l'ingestion.
     * Convention de laboratoire : prefixe « CONF_ » => CONFIDENTIEL.
     * En production, cette information proviendrait de la GED ou d'un
     * referentiel d'habilitation, jamais du nom de fichier seul.
     */
    static String classifier(String docName) {
        String n = docName == null ? "" : docName.toUpperCase(java.util.Locale.ROOT);
        return (n.startsWith("CONF_") || n.contains("_CONFIDENTIEL"))
                ? KbChunk.Classification.CONFIDENTIEL
                : KbChunk.Classification.PUBLIC;
    }

    private int ingestText(String docName, String text) {
        String classification = classifier(docName);
        List<Section> sections = splitSections(text);
        List<KbChunk> toSave = new ArrayList<>();
        int index = 0;
        int suspects = 0;
        for (Section section : sections) {
            String title = "0".equals(section.number()) ? section.title()
                    : section.number() + ". " + section.title();
            for (String piece : chunkText(section.body())) {
                KbChunk chunk = new KbChunk();
                chunk.setDocName(docName);
                chunk.setSection(section.number());
                chunk.setTitle(title);
                chunk.setChunkIndex(index++);
                chunk.setContent(piece);
                chunk.setClassification(classification);
                if (MOTIFS_ADVERSARIAUX.matcher(piece).find()) {
                    suspects++;
                    log.warn("SECURITE - instruction adversariale potentielle detectee a "
                            + "l'ingestion : document « {} », section « {} ». Le fragment est "
                            + "indexe mais sera transmis au LLM comme DONNEE non fiable.",
                            docName, title);
                }
                toSave.add(chunk);
            }
        }
        repository.saveAll(toSave);
        if (suspects > 0) {
            log.warn("SECURITE - document « {} » : {} fragment(s) porteur(s) de motifs "
                    + "d'injection. A verifier avant mise en production.", docName, suspects);
        }
        log.info("Document « {} » classe {} : {} chunks", docName, classification, toSave.size());
        return toSave.size();
    }

    private List<Section> splitSections(String text) {
        Matcher matcher = SECTION_PATTERN.matcher(text);
        List<int[]> positions = new ArrayList<>();
        List<String[]> headers = new ArrayList<>();
        while (matcher.find()) {
            positions.add(new int[]{matcher.start(), matcher.end()});
            headers.add(new String[]{matcher.group(1), matcher.group(2).trim()});
        }
        if (positions.size() < 2) {
            return List.of(new Section("0", "Document", text));
        }
        List<Section> sections = new ArrayList<>();
        for (int i = 0; i < positions.size(); i++) {
            int bodyStart = positions.get(i)[1];
            int bodyEnd = (i + 1 < positions.size()) ? positions.get(i + 1)[0] : text.length();
            String body = text.substring(bodyStart, bodyEnd).trim();
            sections.add(new Section(headers.get(i)[0], headers.get(i)[1], body));
        }
        return sections;
    }

    private List<String> chunkText(String body) {
        List<String> chunks = new ArrayList<>();
        if (body == null || body.isBlank()) {
            return chunks;
        }
        String[] lines = body.split("\\r?\\n");
        StringBuilder buffer = new StringBuilder();
        for (String line : lines) {
            buffer.append(line).append('\n');
            if (buffer.length() >= CHUNK_TARGET) {
                chunks.add(buffer.toString().trim());
                String tail = buffer.substring(Math.max(0, buffer.length() - CHUNK_OVERLAP));
                buffer = new StringBuilder(tail);
            }
        }
        String last = buffer.toString().trim();
        if (last.length() > 40 || (chunks.isEmpty() && !last.isEmpty())) {
            chunks.add(last);
        }
        return chunks;
    }

    private void embedMissing() {
        if (!embeddingClient.isEnabled()) {
            log.info("Embeddings désactivés (aucune clé API) : la recherche RAG fonctionne en mode lexical.");
            return;
        }
        List<KbChunk> pending = repository.findAll().stream()
                .filter(c -> c.getEmbeddingJson() == null || c.getEmbeddingJson().isBlank())
                .toList();
        if (pending.isEmpty()) {
            return;
        }
        log.info("Calcul des embeddings pour {} chunks...", pending.size());
        for (int i = 0; i < pending.size(); i += EMBED_BATCH) {
            List<KbChunk> batch = pending.subList(i, Math.min(i + EMBED_BATCH, pending.size()));
            List<String> texts = batch.stream()
                    .map(c -> TextUtil.truncate(c.getTitle() + "\n" + c.getContent(), 2000))
                    .toList();
            try {
                List<double[]> vectors = embeddingClient.embed(texts);
                for (int j = 0; j < batch.size(); j++) {
                    batch.get(j).setEmbeddingJson(mapper.writeValueAsString(vectors.get(j)));
                }
                repository.saveAll(batch);
            } catch (Exception e) {
                log.warn("Échec du calcul d'embeddings (lot {}) : {}. Le mode lexical prend le relais.",
                        i / EMBED_BATCH, e.getMessage());
                return;
            }
        }
        log.info("Embeddings calculés et persistés.");
    }

    private record Section(String number, String title, String body) {
    }
}
