package ma.crediz.app.catalog;

import java.util.Locale;

public enum ProductType {

    CREDIT_PERSONNEL("Crédit Personnel", 500_000L, 6, 120, 7.9),
    CREDIT_AUTO("Crédit Auto", null, 12, 72, 6.9),
    CREDIT_AUTO_LOA("Crédit Auto LOA", null, 12, 72, 6.5),
    REGROUPEMENT_CREDITS("Regroupement des Crédits", 300_000L, 6, 84, 8.5),
    CREDIT_EQUIPEMENT("Crédit Équipement", 150_000L, 6, 86, 7.5),
    LEASING_PROFESSIONNEL("Leasing Professionnel", null, 6, 120, 7.0);

    private final String label;
    private final Long maxAmount;
    private final int minDuration;
    private final int maxDuration;
    /**
     * Taux annuel INDICATIF utilisé uniquement pour la simulation affichée au client
     * (non contractuel, à confirmer après étude du dossier) : aucun taux réel CREDIZ/SOFAC
     * n'existe dans ce dépôt, ce sont des valeurs de démonstration facilement ajustables ici.
     */
    private final double indicativeAnnualRatePercent;

    ProductType(String label, Long maxAmount, int minDuration, int maxDuration, double indicativeAnnualRatePercent) {
        this.label = label;
        this.maxAmount = maxAmount;
        this.minDuration = minDuration;
        this.maxDuration = maxDuration;
        this.indicativeAnnualRatePercent = indicativeAnnualRatePercent;
    }

    public String getLabel() { return label; }
    public Long getMaxAmount() { return maxAmount; }
    public int getMinDuration() { return minDuration; }
    public int getMaxDuration() { return maxDuration; }
    public double getIndicativeAnnualRatePercent() { return indicativeAnnualRatePercent; }

    public static ProductType fromKey(String key) {
        if (key == null) {
            return null;
        }
        try {
            return valueOf(key.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
