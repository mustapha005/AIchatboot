package ma.crediz.app.analytics;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tableau de bord administrateur : comptes, volumes/répartitions des
 * demandes, activité du chat. Calculs mutualisés dans AnalyticsService.
 */
@RestController
@RequestMapping("/api/admin/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("users", analyticsService.users());
        out.put("requests", analyticsService.requests());
        out.put("chat", analyticsService.chat());
        return out;
    }
}
