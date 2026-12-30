package ma.crediz.app.analytics;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tableau de bord agent SOFAC : mêmes agrégats "demandes" et "chat" que
 * l'administrateur (volumes, répartitions, taux d'acceptation, activité),
 * sans les statistiques de comptes qui restent réservées à l'administrateur.
 * Route sous /api/agent/** : déjà ouverte aux rôles AGENT et ADMIN par
 * SecurityConfig, aucun changement d'autorisation nécessaire.
 */
@RestController
@RequestMapping("/api/agent/analytics")
public class AgentAnalyticsController {

    private final AnalyticsService analyticsService;

    public AgentAnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requests", analyticsService.requests());
        out.put("chat", analyticsService.chat());
        return out;
    }
}
