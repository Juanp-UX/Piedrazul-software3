package com.unicauca.piedrazul.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * Decodificador de JWT para el resource server.
 * <p>
 * ¿Por qué no se deja solo a Spring Boot? Porque el backend vive detrás del
 * gateway nginx: el navegador llega a Keycloak por la URL pública
 * ({@code https://<gateway>/auth/realms/piedrazul}) y ese es el valor del claim
 * {@code iss}, pero el backend obtiene las claves por {@code jwk-set-uri}, que
 * puede ser una URL distinta (en local, la red interna de Docker; en Render,
 * la URL pública de Keycloak, porque los web services free no reciben tráfico
 * por la red privada), sin el prefijo {@code /auth}.
 * <p>
 * Si se configuran {@code issuer-uri} y {@code jwk-set-uri} a la vez, Spring
 * Boot ignora el {@code issuer-uri} y <b>no valida el emisor</b>. Aquí se
 * combinan explícitamente las dos cosas:
 * <ul>
 *   <li>claves públicas: {@code jwk-set-uri} (sin descubrimiento OIDC);</li>
 *   <li>emisor esperado: {@code issuer-uri} (URL pública que ve el navegador).</li>
 * </ul>
 * Ventaja adicional: el backend arranca sin necesitar a Keycloak disponible,
 * porque no hace descubrimiento OIDC al inicio.
 */
@Configuration
public class JwtDecoderConfig {

    @Bean
    public NimbusJwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String jwkSetUri,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuerUri) {

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();

        OAuth2TokenValidator<Jwt> validators = new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuerUri));

        decoder.setJwtValidator(validators);
        return decoder;
    }
}
