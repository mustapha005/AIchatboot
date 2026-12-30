package ma.crediz.app.security;

import java.util.Set;
import ma.crediz.app.rag.KbChunk;
import ma.crediz.app.user.Role;
import ma.crediz.app.user.User;
import org.springframework.stereotype.Component;

/**
 * Politique d'habilitation documentaire (partie 7 et 10.2 du sujet).
 *
 * Determine, pour un utilisateur authentifie, les niveaux de confidentialite
 * qu'il a le droit de consulter. Cette decision est prise par le BACKEND, a
 * partir du role porte par le jeton JWT verifie -- jamais a partir d'une
 * affirmation de l'utilisateur dans la conversation, ni d'une consigne du
 * prompt systeme, qui seraient toutes deux contournables.
 *
 * Regle appliquee :
 *   CLIENT          -> documents PUBLIC uniquement
 *   AGENT / ADMIN   -> documents PUBLIC et CONFIDENTIEL
 */
@Component
public class DocumentAccessPolicy {

    private static final Set<String> PUBLIC_SEUL =
            Set.of(KbChunk.Classification.PUBLIC);
    private static final Set<String> TOUT =
            Set.of(KbChunk.Classification.PUBLIC, KbChunk.Classification.CONFIDENTIEL);

    /** Niveaux consultables par cet utilisateur. Defensif : null -> PUBLIC seul. */
    public Set<String> niveauxAutorises(User utilisateur) {
        if (utilisateur == null || utilisateur.getRole() == null) {
            return PUBLIC_SEUL;
        }
        return (utilisateur.getRole() == Role.AGENT || utilisateur.getRole() == Role.ADMIN)
                ? TOUT
                : PUBLIC_SEUL;
    }

    public boolean peutConsulter(User utilisateur, KbChunk fragment) {
        return niveauxAutorises(utilisateur).contains(fragment.getClassification());
    }
}
