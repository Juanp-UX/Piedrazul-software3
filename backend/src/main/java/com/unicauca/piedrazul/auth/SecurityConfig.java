package com.unicauca.piedrazul.auth;

import com.unicauca.piedrazul.auth.security.UsuarioJwtConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * La API es un <b>resource server OAuth2</b>: Keycloak emite los JWT y Spring
 * Security los valida (firma contra el JWKS del realm, expiración y emisor).
 * El {@code JwtDecoder} se configura en {@link JwtDecoderConfig} a partir de
 * {@code spring.security.oauth2.resourceserver.jwt.*} en application.yaml.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final UsuarioJwtConverter usuarioJwtConverter;

    /** Lista separada por comas; con el gateway nginx el frontend es mismo origen. */
    private final String allowedOrigins;

    public SecurityConfig(UsuarioJwtConverter usuarioJwtConverter,
                          @Value("${app.cors.allowed-origins:http://localhost:4200}") String allowedOrigins) {
        this.usuarioJwtConverter = usuarioJwtConverter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .headers(headers -> headers
                        // Previene Clickjacking bloqueando que la API se incruste en iframes
                        .frameOptions(frame -> frame.deny())
                        // Configura las Políticas de Seguridad de Contenido (CSP)
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self'"))
                        // Habilita explícitamente X-Content-Type-Options: nosniff
                        .contentTypeOptions(contentType -> {})
                )
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Health check de Render y metricas para Prometheus.
                        // /actuator/prometheus queda publico SOLO para la demo.
                        .requestMatchers("/actuator/health", "/actuator/health/**",
                                "/actuator/info", "/actuator/prometheus").permitAll()
                        // Único endpoint público: el autorregistro de pacientes.
                        .requestMatchers(HttpMethod.POST, "/api/users/registro/paciente").permitAll()
                        // Crear otros usuarios (administrador, profesional...) es una
                        // operación administrativa; antes estaba abierta a cualquiera.
                        .requestMatchers("/api/users/registro/**").hasRole("ADMINISTRADOR")
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(usuarioJwtConverter)));

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(java.util.Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setAllowCredentials(true);
        // Sin esto, el navegador bloquea el acceso desde JS a headers custom
        // en peticiones cross-origin (ej. X-Total-Count en /citas/.../fecha).
        configuration.setExposedHeaders(List.of("X-Total-Count"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
