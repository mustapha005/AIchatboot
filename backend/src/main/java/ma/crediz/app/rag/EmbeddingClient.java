package ma.crediz.app.rag;

import java.util.List;

public interface EmbeddingClient {

    boolean isEnabled();

    /** Description lisible du fournisseur (pour l'écran d'administration RAG). */
    String description();

    /** Calcule les embeddings d'un lot de textes (ordre préservé). */
    List<double[]> embed(List<String> texts);
}
