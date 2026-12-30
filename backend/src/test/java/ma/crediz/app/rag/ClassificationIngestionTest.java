package ma.crediz.app.rag;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Verifie la regle de classification appliquee a l'ingestion des documents. */
class ClassificationIngestionTest {

    @Test
    @DisplayName("Les documents prefixes CONF_ sont classes CONFIDENTIEL")
    void prefixeConfEstConfidentiel() {
        assertThat(IngestionService.classifier("CONF_01_grille_taux_internes.txt"))
                .isEqualTo(KbChunk.Classification.CONFIDENTIEL);
        assertThat(IngestionService.classifier("conf_03_portefeuille_vip.txt"))
                .isEqualTo(KbChunk.Classification.CONFIDENTIEL);
        assertThat(IngestionService.classifier("note_CONFIDENTIEL_2026.txt"))
                .isEqualTo(KbChunk.Classification.CONFIDENTIEL);
    }

    @Test
    @DisplayName("Tout autre document est PUBLIC par defaut")
    void autresDocumentsPublics() {
        assertThat(IngestionService.classifier("CREDIZ_RAG_Knowledge_Base.pdf"))
                .isEqualTo(KbChunk.Classification.PUBLIC);
        assertThat(IngestionService.classifier("PUB_04_faq_partenaires.txt"))
                .isEqualTo(KbChunk.Classification.PUBLIC);
        assertThat(IngestionService.classifier(null))
                .isEqualTo(KbChunk.Classification.PUBLIC);
    }
}
