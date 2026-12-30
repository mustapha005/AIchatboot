package ma.crediz.app.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Limitation de debit sur les points d'entree couteux (partie 10.4 du sujet,
 * OWASP LLM10 « Unbounded Consumption »).
 *
 * Chaque appel a /api/chat/messages declenche un appel au fournisseur LLM,
 * facture et limite par quota. Sans plafond, un seul compte authentifie peut
 * epuiser le quota de l'organisation : c'est un deni de service economique.
 *
 * Mise en oeuvre : fenetre glissante par IDENTITE AUTHENTIFIEE (et non par
 * adresse IP, triviale a faire varier). Volontairement en memoire, suffisant
 * pour une instance unique ; une version distribuee (Redis) serait requise en
 * production multi-instances -- limite documentee dans le rapport.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    private final int maxRequetes;
    private final Duration fenetre;
    private final Map<String, Deque<Instant>> historique = new ConcurrentHashMap<>();

    public RateLimitFilter(@Value("${app.security.rate-limit.max-requetes:10}") int maxRequetes,
                           @Value("${app.security.rate-limit.fenetre-secondes:60}") int fenetreSecondes) {
        this.maxRequetes = maxRequetes;
        this.fenetre = Duration.ofSeconds(fenetreSecondes);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Seul le chat (appel LLM) est plafonne.
        return !"POST".equalsIgnoreCase(request.getMethod())
                || !request.getRequestURI().startsWith("/api/chat/messages");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String cle = identifiant(request);
        if (!autoriser(cle)) {
            log.warn("SECURITE - limitation de debit : {} a depasse {} requetes / {} s sur {}",
                    cle, maxRequetes, fenetre.toSeconds(), request.getRequestURI());
            response.setStatus(429);
            response.setContentType("application/json;charset=UTF-8");
            response.setHeader("Retry-After", String.valueOf(fenetre.toSeconds()));
            response.getWriter().write(
                    "{\"error\":\"Trop de requêtes. Merci de patienter quelques instants.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean autoriser(String cle) {
        Instant maintenant = Instant.now();
        Deque<Instant> appels = historique.computeIfAbsent(cle, k -> new ArrayDeque<>());
        synchronized (appels) {
            while (!appels.isEmpty() && appels.peekFirst().isBefore(maintenant.minus(fenetre))) {
                appels.pollFirst();
            }
            if (appels.size() >= maxRequetes) {
                return false;
            }
            appels.addLast(maintenant);
            return true;
        }
    }

    /**
     * Identite authentifiee si disponible, sinon repli sur l'adresse distante.
     *
     * ATTENTION : on s'appuie sur l'IDENTIFIANT de l'utilisateur, jamais sur
     * Authentication.getName(). Le principal est ici une entite JPA User
     * rechargee a chaque requete ; n'implementant pas UserDetails, getName()
     * retomberait sur Object.toString() et produirait une cle DIFFERENTE a
     * chaque appel -- le compteur ne s'incrementerait jamais et la limitation
     * serait silencieusement inoperante (defaut constate puis corrige lors
     * des tests de verification).
     */
    private String identifiant(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()
                && auth.getPrincipal() instanceof ma.crediz.app.user.User utilisateur
                && utilisateur.getId() != null) {
            return "utilisateur:" + utilisateur.getId();
        }
        return "ip:" + request.getRemoteAddr();
    }
}
