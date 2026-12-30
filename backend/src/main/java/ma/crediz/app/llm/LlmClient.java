package ma.crediz.app.llm;

import java.util.List;

public interface LlmClient {

    boolean isConfigured();

    String name();

    /** Envoie le prompt système et l'historique, renvoie le texte brut du modèle. */
    String complete(String system, List<LlmMessage> messages);
}
