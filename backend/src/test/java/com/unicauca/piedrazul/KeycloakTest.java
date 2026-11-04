package com.unicauca.piedrazul;

import com.unicauca.piedrazul.shared.RolUsuario;
import com.unicauca.piedrazul.users.IUsuarioService;
import com.unicauca.piedrazul.users.dto.UsuarioDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import com.unicauca.piedrazul.auth.security.UsuarioJwtConverter;
import java.time.Instant;
import java.util.Optional;
import com.unicauca.piedrazul.auth.security.UsuarioAuthenticationToken;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class KeycloakTest {

    @Mock
    private IUsuarioService usuarioService;

    @InjectMocks
    private UsuarioJwtConverter usuarioJwtConverter;

    private Jwt jwtValido;
    private UsuarioDTO usuarioDTOActivo;

    @BeforeEach
    void setUp() {
        jwtValido = Jwt.withTokenValue("token-simulado-xyz")
                .header("alg", "RS256")
                .claim("preferred_username", "jperez")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        usuarioDTOActivo = UsuarioDTO.builder()
                .id(10L)
                .login("jperez")
                .nombreCompleto("Juan Pérez")
                .rol(RolUsuario.administrador)
                .activo(true)
                .build();
    }

    @Nested
    @DisplayName("Escenarios Exitosos")
    class EscenariosExitosos {

        @Test
        @DisplayName("Debe convertir JWT en UsuarioAuthenticationToken cuando el usuario existe y está activo")
        void convert_UsuarioActivo_RetornaAuthenticationToken() {
            // Arrange
            when(usuarioService.buscarPorLogin("jperez")).thenReturn(Optional.of(usuarioDTOActivo));

            // Act
            AbstractAuthenticationToken auth = usuarioJwtConverter.convert(jwtValido);

            // Assert
            assertNotNull(auth);
            assertTrue(auth instanceof UsuarioAuthenticationToken);

            boolean tieneRolAdmin = auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .anyMatch("ROLE_ADMINISTRADOR"::equals);

            assertTrue(tieneRolAdmin, "Debe contener la autoridad ROLE_ADMINISTRADOR");
            verify(usuarioService, times(1)).buscarPorLogin("jperez");
        }
    }

    @Nested
    @DisplayName("Escenarios de Excepción")
    class EscenariosExcepcion {

        @Test
        @DisplayName("Debe lanzar InvalidBearerTokenException si el token no incluye el claim preferred_username")
        void convert_SinClaimLogin_LanzaInvalidBearerTokenException() {
            // Arrange
            Jwt jwtSinLogin = Jwt.withTokenValue("token-sin-claim")
                    .header("alg", "RS256")
                    .claim("sub", "12345")
                    .issuedAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(3600))
                    .build();

            // Act & Assert
            InvalidBearerTokenException ex = assertThrows(
                    InvalidBearerTokenException.class,
                    () -> usuarioJwtConverter.convert(jwtSinLogin)
            );

            assertTrue(ex.getMessage().contains("preferred_username"));
            verify(usuarioService, never()).buscarPorLogin(anyString());
        }

        @Test
        @DisplayName("Debe lanzar BadCredentialsException si el usuario no está registrado en la base de datos")
        void convert_UsuarioNoEncontrado_LanzaBadCredentialsException() {
            // Arrange
            when(usuarioService.buscarPorLogin("jperez")).thenReturn(Optional.empty());

            // Act & Assert
            BadCredentialsException ex = assertThrows(
                    BadCredentialsException.class,
                    () -> usuarioJwtConverter.convert(jwtValido)
            );

            assertTrue(ex.getMessage().contains("no está registrado en Piedrazul"));
        }

        @Test
        @DisplayName("Debe lanzar DisabledException si el usuario está desactivado en la base de datos")
        void convert_UsuarioDesactivado_LanzaDisabledException() {
            // Arrange
            usuarioDTOActivo.setActivo(false);
            when(usuarioService.buscarPorLogin("jperez")).thenReturn(Optional.of(usuarioDTOActivo));

            // Act & Assert
            DisabledException ex = assertThrows(
                    DisabledException.class,
                    () -> usuarioJwtConverter.convert(jwtValido)
            );

            assertTrue(ex.getMessage().contains("está desactivado"));
        }
    }
}