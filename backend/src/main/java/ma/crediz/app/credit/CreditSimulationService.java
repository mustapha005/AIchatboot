package ma.crediz.app.credit;

import ma.crediz.app.catalog.ProductType;
import org.springframework.stereotype.Service;

/**
 * Calcul déterministe d'une simulation de mensualité (amortissement à taux
 * constant), à partir du taux annuel indicatif du produit (cf. {@link ProductType}).
 * Le LLM ne fait jamais ce calcul lui-même : il reprend tel quel le résultat
 * fourni ici, présenté au client comme une estimation non contractuelle.
 */
@Service
public class CreditSimulationService {

    public record Simulation(
            long amount,
            int months,
            double annualRatePercent,
            long monthlyPayment,
            long totalCost,
            long totalInterest) {
    }

    public Simulation simulate(ProductType product, long amount, int months) {
        double monthlyRate = product.getIndicativeAnnualRatePercent() / 100.0 / 12.0;
        double factor = Math.pow(1 + monthlyRate, months);
        double monthlyPayment = amount * monthlyRate * factor / (factor - 1);
        long monthlyRounded = Math.round(monthlyPayment);
        long totalCost = monthlyRounded * months;
        return new Simulation(
                amount, months, product.getIndicativeAnnualRatePercent(),
                monthlyRounded, totalCost, totalCost - amount);
    }
}
