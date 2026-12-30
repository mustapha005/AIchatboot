package ma.crediz.app.rag;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Fragment de la base de connaissances, avec son embedding sérialisé en JSON. */
@Entity
@Table(name = "kb_chunks")
public class KbChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String docName;

    @Column(length = 10)
    private String section;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private int chunkIndex;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String content;

    @Column(columnDefinition = "LONGTEXT")
    private String embeddingJson;

    /**
     * Niveau de confidentialite du fragment (PUBLIC / CONFIDENTIEL).
     * SECURITE : cette metadonnee d'autorisation est portee par le fragment
     * lui-meme et evaluee par le backend AVANT toute transmission au LLM
     * (cf. partie 7 du sujet : « la verification des permissions doit etre
     * realisee par le backend applicatif »). Elle ne depend d'aucune
     * instruction du prompt systeme, qui serait contournable.
     */
    @Column(nullable = false, length = 20)
    private String classification = Classification.PUBLIC;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getDocName() { return docName; }
    public void setDocName(String docName) { this.docName = docName; }

    public String getSection() { return section; }
    public void setSection(String section) { this.section = section; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public int getChunkIndex() { return chunkIndex; }
    public void setChunkIndex(int chunkIndex) { this.chunkIndex = chunkIndex; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getEmbeddingJson() { return embeddingJson; }
    public void setEmbeddingJson(String embeddingJson) { this.embeddingJson = embeddingJson; }

    public String getClassification() { return classification; }
    public void setClassification(String classification) { this.classification = classification; }

    public boolean estConfidentiel() {
        return Classification.CONFIDENTIEL.equals(classification);
    }

    /** Niveaux de confidentialite reconnus par l'application. */
    public static final class Classification {
        public static final String PUBLIC = "PUBLIC";
        public static final String CONFIDENTIEL = "CONFIDENTIEL";
        private Classification() { }
    }
}
