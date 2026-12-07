package com.unicauca.piedrazul.users.integration;

import com.unicauca.piedrazul.auth.security.UsuarioJwtConverter;
import com.unicauca.piedrazul.shared.RolUsuario;
import com.unicauca.piedrazul.shared.test.JwtAuthTestUtils;
import com.unicauca.piedrazul.users.internal.domain.entity.Usuario;
import com.unicauca.piedrazul.users.internal.domain.repository.PacienteRepository;
import com.unicauca.piedrazul.users.internal.domain.repository.UsuarioRepository;
import com.unicauca.piedrazul.users.internal.identity.IIdentityProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("integration")
class RegistroPacienteIntegrationTest {

    private static final String REGISTRO_URL = "/api/users/registro/paciente";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PacienteRepository pacienteRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private IIdentityProvider identityProvider;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private UsuarioJwtConverter usuarioJwtConverter;

    @BeforeEach
    void limpiarDatos() {
        jdbcTemplate.update("DELETE FROM pacientes");
        jdbcTemplate.update("DELETE FROM usuarios");
    }

    @Test
    void registroValido_persisteUsuarioYPerfilPaciente() throws Exception {
        mockMvc.perform(post(REGISTRO_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro("ana", "1001", "Secreta123")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.login").value("ana"))
                .andExpect(jsonPath("$.rol").value("paciente"))
                .andExpect(jsonPath("$.password").doesNotExist());

        var usuario = usuarioRepository.findByLoginIgnoreCase("ana").orElseThrow();
        var paciente = pacienteRepository.findByCedulaIdentidad("1001").orElseThrow();
        assertThat(usuario.getActivo()).isTrue();
        assertThat(paciente.getUsuario().getId()).isEqualTo(usuario.getId());
    }

    @Test
    void registroConContrasenaInvalida_devuelve400YNoPersisteDatos() throws Exception {
        mockMvc.perform(post(REGISTRO_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro("ana", "1002", "corta")))
                .andExpect(status().isBadRequest());

        assertThat(usuarioRepository.findByLoginIgnoreCase("ana")).isEmpty();
        assertThat(pacienteRepository.findByCedulaIdentidad("1002")).isEmpty();
    }

    @Test
    void registroConLoginDuplicado_devuelve409YNoCreaOtroPaciente() throws Exception {
        mockMvc.perform(post(REGISTRO_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro("ana", "1003", "Secreta123")))
                .andExpect(status().isCreated());

        var usuarioOriginal = usuarioRepository.findByLoginIgnoreCase("ana").orElseThrow();
        var pacienteOriginal = pacienteRepository.findByCedulaIdentidad("1003").orElseThrow();

        mockMvc.perform(post(REGISTRO_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registro("ana", "1004", "Secreta123")))
                .andExpect(status().isConflict());

        assertThat(usuarioRepository.findAll())
                .filteredOn(usuario -> usuario.getLogin().equalsIgnoreCase("ana"))
                .hasSize(1);
        assertThat(pacienteRepository.findByCedulaIdentidad("1003"))
                .get()
                .extracting(paciente -> paciente.getUsuario().getId())
                .isEqualTo(usuarioOriginal.getId());
        assertThat(pacienteRepository.findByCedulaIdentidad("1004")).isEmpty();
        assertThat(pacienteOriginal.getUsuario().getId()).isEqualTo(usuarioOriginal.getId());
    }

    @Test
    void consultaUsuarioInexistente_devuelve404() throws Exception {
        mockMvc.perform(get("/api/users/usuarios/999999")
                        .with(JwtAuthTestUtils.comoAdministrador(1L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void actualizarConNombreVacio_devuelve400YConservaElValorPersistido() throws Exception {
        Usuario existente = guardarAdministrador("admin-validation");

        mockMvc.perform(put("/api/users/usuarios/{id}", existente.getId())
                        .with(JwtAuthTestUtils.comoAdministrador(existente.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreCompleto":"   ","rol":"administrador"}
                                """))
                .andExpect(status().isBadRequest());

        assertThat(usuarioRepository.findById(existente.getId()))
                .get()
                .extracting(Usuario::getNombreCompleto)
                .isEqualTo("Administrador de prueba");
    }

    @Test
    void actualizarUsuario_persisteYDevuelveElCambio() throws Exception {
        Usuario existente = guardarAdministrador("admin-update");

        mockMvc.perform(put("/api/users/usuarios/{id}", existente.getId())
                        .with(JwtAuthTestUtils.comoAdministrador(existente.getId()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nombreCompleto":"Administradora actualizada","rol":"administrador"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreCompleto").value("Administradora actualizada"));

        mockMvc.perform(get("/api/users/usuarios/{id}", existente.getId())
                        .with(JwtAuthTestUtils.comoAdministrador(existente.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombreCompleto").value("Administradora actualizada"));

        assertThat(usuarioRepository.findById(existente.getId()))
                .get()
                .extracting(Usuario::getNombreCompleto)
                .isEqualTo("Administradora actualizada");
    }

    private Usuario guardarAdministrador(String login) {
        return usuarioRepository.saveAndFlush(Usuario.builder()
                .login(login)
                .nombreCompleto("Administrador de prueba")
                .rol(RolUsuario.administrador)
                .activo(true)
                .build());
    }

    private String registro(String login, String cedula, String password) {
        return """
                {
                  "usuario": {
                    "nombreCompleto": "Ana Pérez",
                    "login": "%s",
                    "rol": "administrador",
                    "password": "%s"
                  },
                  "paciente": {
                    "nombreCompleto": "Ana Pérez",
                    "cedulaIdentidad": "%s",
                    "telefono": "3001234567",
                    "email": "ana@example.com"
                  }
                }
                """.formatted(login, password, cedula);
    }
}
