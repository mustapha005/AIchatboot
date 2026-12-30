package ma.crediz.app.rag;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class TextUtil {

    private TextUtil() {
    }

    public static String stripAccents(String input) {
        if (input == null) {
            return "";
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}+", "");
    }

    public static String normalizeForSearch(String input) {
        return stripAccents(input).toLowerCase(Locale.ROOT);
    }

    public static List<String> tokenize(String input) {
        String normalized = normalizeForSearch(input);
        String[] parts = normalized.split("[^\\p{L}\\p{N}]+");
        return Arrays.stream(parts).filter(t -> t.length() > 1).toList();
    }

    public static String truncate(String input, int maxLength) {
        if (input == null) {
            return "";
        }
        if (input.length() <= maxLength) {
            return input;
        }
        return input.substring(0, maxLength) + "...";
    }
}
