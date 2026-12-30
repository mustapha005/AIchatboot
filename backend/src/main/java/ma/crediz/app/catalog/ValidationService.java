package ma.crediz.app.catalog;

import java.time.LocalDate;
import java.time.Period;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.regex.Pattern;
import ma.crediz.app.rag.TextUtil;
import org.springframework.stereotype.Service;

/**
 * Validation et normalisation côté serveur des champs extraits par le LLM (EF-10).
 * Le LLM normalise déjà en amont ; ce service constitue le filet de sécurité déterministe.
 */
@Service
public class ValidationService {

    public record Result(boolean ok, String value, String error) {
        public static Result ok(String value) { return new Result(true, value, null); }
        public static Result err(String error) { return new Result(false, null, error); }
    }

    private static final DateTimeFormatter DATE_IN = DateTimeFormatter.ofPattern("d/M/uuuu");
    private static final DateTimeFormatter DATE_OUT = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final Pattern CIN_PATTERN = Pattern.compile("^[A-Z]{1,2}[0-9]{4,7}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]{2,}$");

    public Result validate(ProductType product, FieldSpec spec, String raw) {
        if (raw == null) {
            return Result.err("valeur vide");
        }
        String value = raw.trim();
        if (value.isEmpty() || value.equalsIgnoreCase("null")) {
            return Result.err("valeur vide");
        }
        switch (spec.type()) {
            case TEXT:
                return Result.ok(value);
            case CIVILITE:
                return civilite(value);
            case EMAIL: {
                String email = value.toLowerCase(Locale.ROOT);
                return EMAIL_PATTERN.matcher(email).matches()
                        ? Result.ok(email)
                        : Result.err("format e-mail invalide (ex. nom@domaine.com)");
            }
            case PHONE_MOBILE: {
                String phone = normalizePhone(value);
                return phone.matches("0[67]\\d{8}")
                        ? Result.ok(phone)
                        : Result.err("numéro mobile invalide (10 chiffres commençant par 06 ou 07)");
            }
            case PHONE_ANY: {
                String phone = normalizePhone(value);
                return phone.matches("0\\d{9}")
                        ? Result.ok(phone)
                        : Result.err("numéro invalide (10 chiffres commençant par 0)");
            }
            case CIN: {
                String cin = value.toUpperCase(Locale.ROOT).replaceAll("[\\s.-]", "");
                return CIN_PATTERN.matcher(cin).matches()
                        ? Result.ok(cin)
                        : Result.err("format CIN invalide (une ou deux lettres suivies de chiffres, ex. AB123456)");
            }
            case RIB: {
                String rib = value.replaceAll("\\D", "");
                return rib.length() == 24
                        ? Result.ok(rib)
                        : Result.err("le RIB doit contenir exactement 24 chiffres");
            }
            case AGE:
                return age(value);
            case DATE_BIRTH:
                return dateBirth(value);
            case DATE_FUTURE:
                return dateFuture(value);
            case MONEY:
                return money(product, spec, value);
            case DURATION_MONTHS:
                return duration(product, value);
            case INT: {
                String digits = value.replaceAll("\\D", "");
                if (digits.isEmpty() || digits.length() > 9) {
                    return Result.err("nombre entier attendu");
                }
                return Result.ok(String.valueOf(Integer.parseInt(digits)));
            }
            case YEAR: {
                String digits = value.replaceAll("\\D", "");
                if (digits.length() != 4) {
                    return Result.err("année sur 4 chiffres attendue");
                }
                int year = Integer.parseInt(digits);
                int max = Year.now().getValue() + 1;
                return (year >= 1990 && year <= max)
                        ? Result.ok(String.valueOf(year))
                        : Result.err("année attendue entre 1990 et " + max);
            }
            case VEHICLE_TYPE: {
                String s = TextUtil.normalizeForSearch(value);
                if (s.contains("neuf")) {
                    return Result.ok("Neuf");
                }
                if (s.contains("occas")) {
                    return Result.ok("Occasion");
                }
                return Result.err("précisez Neuf ou Occasion");
            }
            default:
                return Result.ok(value);
        }
    }

    private Result civilite(String value) {
        String s = TextUtil.normalizeForSearch(value);
        if (s.startsWith("mme") || s.startsWith("madame") || s.startsWith("mlle")
                || s.equals("f") || s.startsWith("femme")) {
            return Result.ok("Mme");
        }
        if (s.startsWith("m") || s.equals("h") || s.startsWith("homme")) {
            return Result.ok("M.");
        }
        return Result.err("précisez M. ou Mme");
    }

    private Result age(String value) {
        String digits = value.replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 3) {
            return Result.err("âge invalide");
        }
        int age = Integer.parseInt(digits);
        if (age < 18) {
            return Result.err("le demandeur doit être majeur (18 ans minimum)");
        }
        if (age > 100) {
            return Result.err("âge incohérent");
        }
        return Result.ok(String.valueOf(age));
    }

    private Result dateBirth(String value) {
        LocalDate date = parseDate(value);
        if (date == null) {
            return Result.err("date invalide, format attendu JJ/MM/AAAA");
        }
        int age = Period.between(date, LocalDate.now()).getYears();
        if (age < 18) {
            return Result.err("le demandeur doit être majeur (18 ans minimum)");
        }
        if (age > 100) {
            return Result.err("date de naissance incohérente");
        }
        return Result.ok(date.format(DATE_OUT));
    }

    private Result dateFuture(String value) {
        LocalDate date = parseDate(value);
        if (date == null) {
            return Result.err("date invalide, format attendu JJ/MM/AAAA");
        }
        if (date.isBefore(LocalDate.now())) {
            return Result.err("la pièce doit être en cours de validité (date déjà passée)");
        }
        return Result.ok(date.format(DATE_OUT));
    }

    private Result money(ProductType product, FieldSpec spec, String value) {
        Long amount = parseAmount(value);
        if (amount == null || amount <= 0) {
            return Result.err("montant invalide, indiquez un nombre en dirhams");
        }
        if ("montant".equals(spec.key()) && product != null && product.getMaxAmount() != null
                && amount > product.getMaxAmount()) {
            return Result.err("dépasse le plafond de " + product.getMaxAmount() + " DH pour le produit " + product.getLabel());
        }
        if ("montantARacheter".equals(spec.key()) && amount > 300_000L) {
            return Result.err("le montant à racheter est plafonné à 300000 DH");
        }
        return Result.ok(String.valueOf(amount));
    }

    private Result duration(ProductType product, String value) {
        String normalized = TextUtil.normalizeForSearch(value);
        String digits = normalized.replaceAll("\\D", "");
        if (digits.isEmpty() || digits.length() > 4) {
            return Result.err("durée en mois attendue");
        }
        int months = Integer.parseInt(digits);
        if (normalized.matches(".*\\b(an|ans|annee|annees)\\b.*")) {
            months = months * 12;
        }
        int min = product != null ? product.getMinDuration() : 1;
        int max = product != null ? product.getMaxDuration() : 240;
        if (months < min || months > max) {
            return Result.err("durée attendue entre " + min + " et " + max + " mois"
                    + (product != null ? " pour le produit " + product.getLabel() : ""));
        }
        return Result.ok(String.valueOf(months));
    }

    private LocalDate parseDate(String value) {
        String s = value.trim().replace('-', '/').replace('.', '/');
        try {
            return LocalDate.parse(s, DATE_IN);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private String normalizePhone(String value) {
        String phone = value.replaceAll("[\\s().-]", "");
        if (phone.startsWith("+212")) {
            phone = "0" + phone.substring(4);
        } else if (phone.startsWith("00212")) {
            phone = "0" + phone.substring(5);
        }
        return phone;
    }

    private Long parseAmount(String value) {
        String cleaned = TextUtil.normalizeForSearch(value)
                .replaceAll("[\\s\\u00a0]", "")
                .replaceAll("(dhs|dh|mad|dirhams|dirham)", "")
                .replace(",", ".");
        double multiplier = 1;
        if (cleaned.endsWith("k") && cleaned.length() > 1) {
            multiplier = 1000;
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        if (cleaned.matches("\\d{1,3}(\\.\\d{3})+")) {
            cleaned = cleaned.replace(".", "");
        }
        if (!cleaned.matches("\\d+(\\.\\d+)?")) {
            return null;
        }
        try {
            return Math.round(Double.parseDouble(cleaned) * multiplier);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
