package com.unicauca.piedrazul.users.integration;

import com.unicauca.piedrazul.shared.RolUsuario;
import com.unicauca.piedrazul.users.dto.PacienteDTO;
import com.unicauca.piedrazul.users.dto.UsuarioDTO;
import com.unicauca.piedrazul.users.internal.application.interfaces.IRegistroService;
import com.unicauca.piedrazul.users.internal.domain.repository.PacienteRepository;
import com.unicauca.piedrazul.users.internal.domain.repository.UsuarioRepository;
import com.unicauca.piedrazul.users.internal.identity.IIdentityProvider;
import com.unicauca.piedrazul.users.internal.identity.IdentityProviderException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

@SpringBootTest
class RegistroServiceRollbackIntegrationTest {

    @Autowired
    private IRegistroService registroService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @MockitoBean
    private IIdentityProvider identityProvider;

    @Test
    void registrarPaciente_siFallaProveedorIdentidad_revierteUsuarioYPerfil() {
        String sufijo = UUID.randomUUID().toString().replace("-", "");
        String login = "rollback" + sufijo.substring(0, 12);
        String cedula = sufijo.substring(12);
        UsuarioDTO usuario = UsuarioDTO.builder()
                .nombreCompleto("Paciente Transaccional")
                .login(login)
                .rol(RolUsuario.paciente)
                .password("Paciente123")
                .build();
        PacienteDTO paciente = PacienteDTO.builder()
                .nombreCompleto("Paciente Transaccional")
                .cedulaIdentidad(cedula)
                .telefono("3001234567")
                .email(login + "@integration.local")
                .build();
        willThrow(new IdentityProviderException("Keycloak no disponible"))
                .given(identityProvider).crearCuenta(any(IIdentityProvider.CuentaNueva.class));

        assertThatThrownBy(() -> registroService.registrarPaciente(usuario, paciente))
                .isInstanceOf(IdentityProviderException.class)
                .hasMessage("Keycloak no disponible");

        verify(identityProvider).crearCuenta(any(IIdentityProvider.CuentaNueva.class));
        assertThat(usuarioRepository.findByLogin(login)).isEmpty();
        assertThat(pacienteRepository.findByCedulaIdentidad(cedula)).isEmpty();
    }
}
