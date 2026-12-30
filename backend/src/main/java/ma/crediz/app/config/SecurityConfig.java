package ma.crediz.app.config;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import ma.crediz.app.auth.JwtAuthFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final ma.crediz.app.security.RateLimitFilter rateLimitFilter;
    private final String corsOrigins;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter,
                          ma.crediz.app.security.RateLimitFilter rateLimitFilter,
                          @Value("${app.cors-origins}") String corsOrigins) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.rateLimitFilter = rateLimitFilter;
        this.corsOrigins = corsOrigins;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .cors(Customizer.withDefaults())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers("/api/auth/login").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/agent/**").hasAnyRole("AGENT", "ADMIN")
                .requestMatchers("/api/chat/**", "/api/client/**").hasRole("CLIENT")
                .anyRequest().authenticated())
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
            // La limitation de debit s'applique APRES l'authentification, afin
            // d'etre indexee sur l'identite reelle et non sur l'adresse IP.
            .addFilterAfter(rateLimitFilter, JwtAuthFilter.class);
        return http.build();
    }

    /**
     * Empeche la double execution du filtre : etant un bean Filter, Spring Boot
     * l'enregistrerait aussi automatiquement dans le conteneur de servlets, ou
     * il s'executerait AVANT l'authentification (donc sans identite).
     */
    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<ma.crediz.app.security.RateLimitFilter>
            desactiverEnregistrementAutoRateLimit(ma.crediz.app.security.RateLimitFilter filtre) {
        org.springframework.boot.web.servlet.FilterRegistrationBean<ma.crediz.app.security.RateLimitFilter> reg =
                new org.springframework.boot.web.servlet.FilterRegistrationBean<>(filtre);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(corsOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
