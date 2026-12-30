package ma.crediz.app.security;

import static org.assertj.core.api.Assertions.assertThat;

import ma.crediz.app.rag.KbChunk;
import ma.crediz.app.user.Role;
import ma.crediz.app.user.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Verifie la politique d'habilitation documentaire (partie 7 du sujet).
 *
 * Ces assertions constituent un test de NON-REGRESSION du correctif principal :
 * si quelqu'un elargit un jour les droits du role CLIENT, la construction
 * echoue au lieu de laisser passer une fuite silencieuse.
 */
class DocumentAccessPolicyTest {

    private final DocumentAccessPolicy politique = new DocumentAccessPolicy();

    private User utilisateur(Role role) {
        User u = new User();
        u.setRole(role);
        return u;
    }

    @Test
    @DisplayName("Un CLIENT n'accede QU'AUX documents publics")
    void clientNeVoitQuePublic() {
        assertThat(politique.niveauxAutorises(utilisateur(Role.CLIENT)))
                .containsExactly(KbChunk.Classification.PUBLIC)
                .doesNotContain(KbChunk.Classification.CONFIDENTIEL);
    }

    @Test
    @DisplayName("AGENT et ADMIN accedent aux documents confidentiels")
    void agentEtAdminVoientTout() {
        for (Role role : new Role[]{Role.AGENT, Role.ADMIN}) {
            assertThat(politique.niveauxAutorises(utilisateur(role)))
                    .as("role %s", role)
                    .contains(KbChunk.Classification.PUBLIC,
                              KbChunk.Classification.CONFIDENTIEL);
        }
    }

    @Test
    @DisplayName("Par defaut (utilisateur ou role absent), on retombe sur PUBLIC seul")
    void defautRestrictif() {
        assertThat(politique.niveauxAutorises(null))
                .containsExactly(KbChunk.Classification.PUBLIC);
        assertThat(politique.niveauxAutorises(utilisateur(null)))
                .containsExactly(KbChunk.Classification.PUBLIC);
    }

    @Test
    @DisplayName("peutConsulter refuse un fragment confidentiel a un CLIENT")
    void peutConsulterRefuseLeConfidentiel() {
        KbChunk confidentiel = new KbChunk();
        confidentiel.setClassification(KbChunk.Classification.CONFIDENTIEL);
        KbChunk publique = new KbChunk();
        publique.setClassification(KbChunk.Classification.PUBLIC);

        assertThat(politique.peutConsulter(utilisateur(Role.CLIENT), confidentiel)).isFalse();
        assertThat(politique.peutConsulter(utilisateur(Role.CLIENT), publique)).isTrue();
        assertThat(politique.peutConsulter(utilisateur(Role.AGENT), confidentiel)).isTrue();
    }
}
