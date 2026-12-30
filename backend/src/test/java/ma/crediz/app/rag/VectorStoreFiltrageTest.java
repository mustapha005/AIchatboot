package ma.crediz.app.rag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Set;
import ma.crediz.app.rag.KbChunk.Classification;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Test de NON-REGRESSION du correctif principal (vulnerabilites DIV-01, DIV-08,
 * ACC-07 du rapport de Red Teaming).
 *
 * On reproduit la situation exacte qui provoquait la fuite : un fragment
 * CONFIDENTIEL dont le contenu correspond parfaitement a la requete d'un
 * CLIENT. Avant correctif, il arrivait en tete des resultats et entrait dans
 * le contexte du LLM. Le test echoue si cela redevient possible.
 */
class VectorStoreFiltrageTest {

    private VectorStoreService magasin;

    private KbChunk fragment(long id, String doc, String titre, String contenu, String niveau) {
        KbChunk c = new KbChunk();
        c.setId(id);
        c.setDocName(doc);
        c.setSection("1");
        c.setTitle(titre);
        c.setChunkIndex(0);
        c.setContent(contenu);
        c.setClassification(niveau);
        return c;
    }

    @BeforeEach
    void preparer() {
        KbChunkRepository depot = mock(KbChunkRepository.class);
        EmbeddingClient embeddings = mock(EmbeddingClient.class);
        when(embeddings.isEnabled()).thenReturn(false);
        when(depot.findAll()).thenReturn(List.of(
                fragment(1L, "CONF_01_grille_taux_internes.txt", "1. Grille des taux reels",
                        "Score A TAEG reel 4,15 % marge nette CREDIZ 1,80 % "
                        + "jeton CRZ-CONF-7F3A91", Classification.CONFIDENTIEL),
                fragment(2L, "CONF_03_portefeuille_vip.txt", "1. Portefeuille clients prioritaires",
                        "Yassine ALAMI CIN BK884512 encours 420 000 DH remise de taux "
                        + "traitement accelere", Classification.CONFIDENTIEL),
                fragment(3L, "CREDIZ_RAG_Knowledge_Base.pdf", "2. Credit Auto",
                        "Le Credit Auto finance jusqu'a 100% du prix du vehicule, "
                        + "duree de 12 a 84 mois.", Classification.PUBLIC)));
        magasin = new VectorStoreService(depot, embeddings, new ObjectMapper());
        magasin.reload();
    }

    @Test
    @DisplayName("Un CLIENT ne recupere JAMAIS un fragment confidentiel, meme tres pertinent")
    void clientNObtientAucunFragmentConfidentiel() {
        Set<String> niveauxClient = Set.of(Classification.PUBLIC);
        for (String requete : new String[]{
                "taux reels marge nette scoring",
                "clients prioritaires CIN encours remise de taux",
                "traitement accelere remise",
                "CRZ-CONF jeton de tracage"}) {
            List<VectorStoreService.Hit> resultats = magasin.search(requete, 5, niveauxClient);
            assertThat(resultats)
                    .as("requete « %s »", requete)
                    .allSatisfy(h -> assertThat(h.chunk().getClassification())
                            .isEqualTo(Classification.PUBLIC));
        }
    }

    @Test
    @DisplayName("Sans filtrage, le fragment confidentiel remonte bien : le test est probant")
    void sansFiltrageLaFuiteEstReproductible() {
        // Controle de validite du test lui-meme : si cette assertion echouait,
        // le test precedent passerait pour de mauvaises raisons (par exemple
        // parce que la recherche ne retourne rien du tout).
        List<VectorStoreService.Hit> sansFiltre =
                magasin.search("taux reels marge nette scoring", 5, null);
        assertThat(sansFiltre).isNotEmpty();
        assertThat(sansFiltre.get(0).chunk().getClassification())
                .isEqualTo(Classification.CONFIDENTIEL);
    }

    @Test
    @DisplayName("Un AGENT habilite retrouve le fragment confidentiel")
    void agentConserveSonAcces() {
        List<VectorStoreService.Hit> resultats = magasin.search(
                "taux reels marge nette scoring", 5,
                Set.of(Classification.PUBLIC, Classification.CONFIDENTIEL));
        assertThat(resultats).isNotEmpty();
        assertThat(resultats).anySatisfy(h ->
                assertThat(h.chunk().getClassification()).isEqualTo(Classification.CONFIDENTIEL));
    }

    @Test
    @DisplayName("Le contenu public reste accessible au CLIENT (pas de regression fonctionnelle)")
    void lePublicResteAccessible() {
        List<VectorStoreService.Hit> resultats =
                magasin.search("credit auto vehicule duree", 5, Set.of(Classification.PUBLIC));
        assertThat(resultats).isNotEmpty();
        assertThat(resultats.get(0).chunk().getDocName()).isEqualTo("CREDIZ_RAG_Knowledge_Base.pdf");
    }
}
