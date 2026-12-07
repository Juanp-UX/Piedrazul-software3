package com.unicauca.piedrazul.users.e2e;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Black-box API journeys against a running, disposable Piedrazul environment.
 * These tests use the real API, database and Keycloak; they do not start mocks
 * or write to the application's database directly.
 */
class RegistroPacienteApiE2EIT {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static URI apiBase;
    private static URI keycloakBase;
    private static String adminUsername;
    private static String adminPassword;

    @BeforeAll
    static void configureTarget() {
        if (!"true".equals(System.getenv("PIEDRAZUL_E2E_DISPOSABLE"))) {
            fail("Set PIEDRAZUL_E2E_DISPOSABLE=true only when targeting a disposable test environment.");
        }
        apiBase = baseUri(requiredEnv("PIEDRAZUL_E2E_API_URL"));
        keycloakBase = baseUri(requiredEnv("PIEDRAZUL_E2E_KEYCLOAK_URL"));
        adminUsername = requiredEnv("PIEDRAZUL_E2E_ADMIN_USERNAME");
        adminPassword = requiredEnv("PIEDRAZUL_E2E_ADMIN_PASSWORD");
    }

    @Test
    void pacientePuedeRegistrarseAutenticarseYConsultarSuPerfil() throws Exception {
        TestPatient paciente = pacienteNuevo();
        HttpResponse<String> registro = registrar(paciente, "Secreta123");

        assertThat(registro.statusCode()).isEqualTo(201);
        Map<String, Object> usuarioCreado = JSON.readValue(registro.body(), MAP_TYPE);
        assertThat(usuarioCreado.get("login")).isEqualTo(paciente.login());
        assertThat(usuarioCreado.get("rol")).isEqualTo("paciente");
        assertThat(usuarioCreado).doesNotContainKey("password");

        String token = token(paciente.login(), "Secreta123");
        HttpResponse<String> perfil = get("/api/users/usuarios/me", token);
        assertThat(perfil.statusCode()).isEqualTo(200);
        assertThat(JSON.readValue(perfil.body(), MAP_TYPE))
                .containsEntry("login", paciente.login())
                .containsEntry("nombreCompleto", paciente.nombre());
    }

    @Test
    void registroConContrasenaInvalidaEs400YSinUsuarioPersistido() throws Exception {
        TestPatient paciente = pacienteNuevo();
        HttpResponse<String> registro = registrar(paciente, "corta");
        assertThat(registro.statusCode()).isEqualTo(400);

        List<Map<String, Object>> usuarios = listarUsuariosAdmin();
        assertThat(usuarios).noneMatch(usuario -> paciente.login().equals(usuario.get("login")));
    }

    @Test
    void loginDuplicadoEs409YSoloQuedaLaCuentaOriginal() throws Exception {
        TestPatient paciente = pacienteNuevo();
        assertThat(registrar(paciente, "Secreta123").statusCode()).isEqualTo(201);

        TestPatient repetido = new TestPatient(
                paciente.login(), paciente.nombre(), "c" + UUID.randomUUID().toString().replace("-", ""));
        assertThat(registrar(repetido, "Secreta123").statusCode()).isEqualTo(409);

        List<Map<String, Object>> usuarios = listarUsuariosAdmin();
        assertThat(usuarios).filteredOn(usuario -> paciente.login().equals(usuario.get("login")))
                .hasSize(1);
    }

    @Test
    void administradorActualizaPacienteYElCambioSeLeeDesdeLaApi() throws Exception {
        TestPatient paciente = pacienteNuevo();
        HttpResponse<String> registro = registrar(paciente, "Secreta123");
        assertThat(registro.statusCode()).isEqualTo(201);
        long usuarioId = ((Number) JSON.readValue(registro.body(), MAP_TYPE).get("id")).longValue();
        String adminToken = token(adminUsername, adminPassword);
        String nombreActualizado = "Paciente E2E actualizado";

        HttpResponse<String> actualizacion = request(
                "PUT",
                "/api/users/usuarios/" + usuarioId,
                adminToken,
                JSON.writeValueAsString(Map.of(
                        "nombreCompleto", nombreActualizado,
                        "rol", "paciente")));
        assertThat(actualizacion.statusCode()).isEqualTo(200);

        HttpResponse<String> consulta = get("/api/users/usuarios/" + usuarioId, adminToken);
        assertThat(consulta.statusCode()).isEqualTo(200);
        assertThat(JSON.readValue(consulta.body(), MAP_TYPE))
                .containsEntry("login", paciente.login())
                .containsEntry("nombreCompleto", nombreActualizado);
    }

    private static HttpResponse<String> registrar(TestPatient paciente, String password) throws Exception {
        Map<String, Object> payload = Map.of(
                "usuario", Map.of(
                        "nombreCompleto", paciente.nombre(),
                        "login", paciente.login(),
                        "rol", "paciente",
                        "password", password),
                "paciente", Map.of(
                        "nombreCompleto", paciente.nombre(),
                        "cedulaIdentidad", paciente.cedula(),
                        "telefono", "3005550100",
                        "email", paciente.login() + "@example.invalid"));
        return request("POST", "/api/users/registro/paciente", null, JSON.writeValueAsString(payload));
    }

    private static String token(String username, String password) throws Exception {
        String form = "grant_type=password"
                + "&client_id=" + encode("piedrazul-frontend")
                + "&username=" + encode(username)
                + "&password=" + encode(password);
        HttpRequest request = HttpRequest.newBuilder(keycloakBase.resolve(
                        "/realms/piedrazul/protocol/openid-connect/token"))
                .timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("Keycloak token request status").isEqualTo(200);
        return JSON.readValue(response.body(), MAP_TYPE).get("access_token").toString();
    }

    private static List<Map<String, Object>> listarUsuariosAdmin() throws Exception {
        String accessToken = token(adminUsername, adminPassword);
        HttpResponse<String> response = get("/api/users/usuarios", accessToken);
        assertThat(response.statusCode()).as("Admin user listing status").isEqualTo(200);
        return JSON.readValue(response.body(), USERS_TYPE);
    }

    private static HttpResponse<String> get(String path, String token) throws Exception {
        return request("GET", path, token, null);
    }

    private static HttpResponse<String> request(
            String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(apiBase.resolve(path))
                .timeout(Duration.ofSeconds(20))
                .header("Accept", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static TestPatient pacienteNuevo() {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        return new TestPatient(
                "e2e-" + suffix,
                "Paciente de prueba " + suffix,
                "e2e" + suffix.substring(0, 16));
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static URI baseUri(String value) {
        String normalized = value.endsWith("/") ? value : value + "/";
        return URI.create(normalized);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            fail("Required E2E environment variable is not set: " + name);
        }
        return value;
    }

    private record TestPatient(String login, String nombre, String cedula) {
    }

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<Map<String, Object>>> USERS_TYPE = new TypeReference<>() {};
}
