package com.roamplan.auth;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Everything is public except /api/admin/**, which needs a valid Google ID token ("Authorization: Bearer ...")
 * whose email is on the admin allow-list. Stateless: no sessions or cookies, so no CSRF tokens are needed.
 */
@Configuration
@EnableConfigurationProperties(AuthProperties.class)
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    SecurityFilterChain api(HttpSecurity http, AuthProperties auth) throws Exception {
        if (!auth.adminEnabled()) {
            log.warn("Admin sign-in is disabled; missing settings: {}", String.join(", ", auth.missingSettings()));
        } else {
            log.info("Admin sign-in enabled for {} account(s)", auth.adminEmailSet().size());
        }
        AuthorizationManager<RequestAuthorizationContext> admins = adminsOnly(auth.adminEmailSet());
        http.csrf(csrf -> csrf.disable())
                .cors(cors -> { })
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(basic -> basic.disable())
                .formLogin(form -> form.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/admin/**").access(admins)
                        .anyRequest().permitAll())
                .oauth2ResourceServer(rs -> rs.jwt(jwt -> { }));
        return http.build();
    }

    @Bean
    JwtDecoder googleIdTokenDecoder(AuthProperties auth) {
        if (!auth.adminEnabled()) {
            return token -> {
                throw new BadJwtException("Admin sign-in is not configured");
            };
        }
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(auth.googleJwkSetUri()).build();
        decoder.setJwtValidator(GoogleIdTokens.validator(auth.googleClientId(), auth.issuerSet()));
        return decoder;
    }

    /** Signed in with Google (token already validated) and the token's email is on the allow-list. */
    static AuthorizationManager<RequestAuthorizationContext> adminsOnly(Set<String> adminEmails) {
        return (authentication, context) -> {
            boolean allowed = authentication.get() instanceof JwtAuthenticationToken token
                    && isAdmin(token.getToken(), adminEmails);
            return new AuthorizationDecision(allowed);
        };
    }

    static boolean isAdmin(Jwt jwt, Set<String> adminEmails) {
        String email = jwt.getClaimAsString("email");
        return email != null && adminEmails.contains(email.trim().toLowerCase(Locale.ROOT));
    }

    /** CORS for the website on another host (GitHub Pages). Applied by Spring Security, before authentication. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${roamplan.cors.allowed-origins:}") List<String> origins) {
        CorsConfiguration config = new CorsConfiguration();
        // Empty = no cross-origin access (local development reaches the API through Vite's same-origin proxy).
        config.setAllowedOrigins(origins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "X-Client-Id", "Authorization"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
