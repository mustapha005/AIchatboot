package ma.crediz.app.llm;

/** Message de conversation transmis au modèle (role = "user" ou "assistant"). */
public record LlmMessage(String role, String content) {
}
