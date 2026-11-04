package com.unicauca.piedrazul;

import com.unicauca.piedrazul.shared.RolUsuario;
import com.unicauca.piedrazul.users.dto.UsuarioDTO;
import com.unicauca.piedrazul.users.events.UserRegisteredEvent;
import com.unicauca.piedrazul.users.internal.application.impl.UsuarioServiceImpl;
import com.unicauca.piedrazul.users.internal.domain.entity.Paciente;
import com.unicauca.piedrazul.users.internal.domain.entity.Usuario;
import com.unicauca.piedrazul.users.internal.domain.exceptions.LoginDuplicadoException;
import com.unicauca.piedrazul.users.internal.domain.exceptions.UsuarioNoEncontradoException;
import com.unicauca.piedrazul.users.internal.domain.repository.PacienteRepository;
import com.unicauca.piedrazul.users.internal.domain.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceImplTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PacienteRepository pacienteRepository;

    @Mock
    private ApplicationEventPublisher events;

    @InjectMocks
    private UsuarioServiceImpl usuarioService;

    private Usuario usuarioPrueba;
    private UsuarioDTO usuarioDTOPrueba;

    @BeforeEach
    void setUp() {
        usuarioPrueba = Usuario.builder()
                .id(1L)
                .nombreCompleto("Juan Pérez")
                .login("jperez")
                .rol(RolUsuario.paciente)
                .activo(true)
                .build();

        usuarioDTOPrueba = UsuarioDTO.builder()
                .id(1L)
                .nombreCompleto("Juan Pérez")
                .login("jperez")
                .rol(RolUsuario.paciente)
                .activo(true)
                .build();
    }

    @Nested
    @DisplayName("Pruebas de Creación de Usuarios")
    class CrearUsuarioTests {

        @Test
        @DisplayName("Debe crear un usuario base y publicar el evento de registro cuando el login no está duplicado")
        void crearUsuarioBase_Exitoso() {
            // Arrange
            when(usuarioRepository.existsByLogin("jperez")).thenReturn(false);
            when(usuarioRepository.save(any(Usuario.class))).thenReturn(usuarioPrueba);

            // Act
            Usuario resultado = usuarioService.crearUsuarioBase(usuarioDTOPrueba);

            // Assert
            assertNotNull(resultado);
            assertEquals("jperez", resultado.getLogin());
            assertEquals("Juan Pérez", resultado.getNombreCompleto());
            assertTrue(resultado.getActivo());

            verify(usuarioRepository, times(1)).save(any(Usuario.class));
            
            // Verificar que se haya publicado el evento correcto
            ArgumentCaptor<UserRegisteredEvent> eventCaptor = ArgumentCaptor.forClass(UserRegisteredEvent.class);
            verify(events, times(1)).publishEvent(eventCaptor.capture());
            
            UserRegisteredEvent eventoPublicado = eventCaptor.getValue();
            assertEquals(1L, eventoPublicado.userId());
            assertEquals("jperez", eventoPublicado.login());
            assertEquals("paciente", eventoPublicado.rol());
        }

        @Test
        @DisplayName("Debe lanzar LoginDuplicadoException si el login ya existe")
        void crearUsuarioBase_LoginDuplicado_LanzaExcepcion() {
            // Arrange
            when(usuarioRepository.existsByLogin("jperez")).thenReturn(true);

            // Act & Assert
            assertThrows(LoginDuplicadoException.class, () -> usuarioService.crearUsuarioBase(usuarioDTOPrueba));
            verify(usuarioRepository, never()).save(any(Usuario.class));
            verify(events, never()).publishEvent(any());
        }
    }

    @Nested
    @DisplayName("Pruebas de Búsqueda y Listado")
    class BusquedaYListadoTests {

        @Test
        @DisplayName("Debe listar todos los usuarios mapeados a DTOs")
        void listarTodos_Exitoso() {
            // Arrange
            when(usuarioRepository.findAll()).thenReturn(List.of(usuarioPrueba));

            // Act
            List<UsuarioDTO> resultado = usuarioService.listarTodos();

            // Assert
            assertFalse(resultado.isEmpty());
            assertEquals(1, resultado.size());
            assertEquals("jperez", resultado.get(0).getLogin());
        }

        @Test
        @DisplayName("Debe listar usuarios filtrados por rol")
        void listarPorRol_Exitoso() {
            // Arrange
            when(usuarioRepository.findByRol(RolUsuario.paciente)).thenReturn(List.of(usuarioPrueba));

            // Act
            List<UsuarioDTO> resultado = usuarioService.listarPorRol(RolUsuario.paciente);

            // Assert
            assertEquals(1, resultado.size());
            assertEquals(RolUsuario.paciente, resultado.get(0).getRol());
        }

        @Test
        @DisplayName("Debe buscar usuario por ID existente")
        void buscarPorId_Exitoso() {
            // Arrange
            when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuarioPrueba));

            // Act
            UsuarioDTO resultado = usuarioService.buscarPorId(1L);

            // Assert
            assertNotNull(resultado);
            assertEquals(1L, resultado.getId());
        }

        @Test
        @DisplayName("Debe lanzar UsuarioNoEncontradoException si el ID no existe")
        void buscarPorId_NoEncontrado_LanzaExcepcion() {
            // Arrange
            when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

            // Act & Assert
            assertThrows(UsuarioNoEncontradoException.class, () -> usuarioService.buscarPorId(99L));
        }

        @Test
        @DisplayName("Debe retornar Optional con DTO cuando el login existe")
        void buscarPorLogin_Exitoso() {
            // Arrange
            when(usuarioRepository.findByLoginIgnoreCase("jperez")).thenReturn(Optional.of(usuarioPrueba));

            // Act
            Optional<UsuarioDTO> resultado = usuarioService.buscarPorLogin("jperez");

            // Assert
            assertTrue(resultado.isPresent());
            assertEquals("jperez", resultado.get().getLogin());
        }
    }

    @Nested
    @DisplayName("Pruebas de Actualización y Estado")
    class ActualizacionYEstadoTests {

        @Test
        @DisplayName("Debe actualizar el nombre y rol del usuario correctamente")
        void actualizarUsuario_Exitoso() {
            // Arrange
            UsuarioDTO dtoActualizacion = UsuarioDTO.builder()
                    .nombreCompleto("Juan Carlos Pérez")
                    .rol(RolUsuario.administrador)
                    .build();

            when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuarioPrueba));
            when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // Act
            UsuarioDTO resultado = usuarioService.actualizarUsuario(1L, dtoActualizacion);

            // Assert
            assertEquals("Juan Carlos Pérez", resultado.getNombreCompleto());
            assertEquals(RolUsuario.administrador, resultado.getRol());
            verify(usuarioRepository, times(1)).save(usuarioPrueba);
        }

        @Test
        @DisplayName("Debe lanzar IllegalArgumentException si el nuevo nombre está vacío o es nulo")
        void actualizarUsuario_NombreVacio_LanzaExcepcion() {
            // Arrange
            UsuarioDTO dtoInvalido = UsuarioDTO.builder().nombreCompleto("   ").build();
            when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuarioPrueba));

            // Act & Assert
            IllegalArgumentException exception = assertThrows(
                    IllegalArgumentException.class,
                    () -> usuarioService.actualizarUsuario(1L, dtoInvalido)
            );
            assertEquals("El nombre no puede estar vacío", exception.getMessage());
            verify(usuarioRepository, never()).save(any(Usuario.class));
        }

        @Test
        @DisplayName("Debe desactivar un usuario existente")
        void desactivarUsuario_Exitoso() {
            // Arrange
            when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuarioPrueba));

            // Act
            usuarioService.desactivarUsuario(1L);

            // Assert
            assertFalse(usuarioPrueba.getActivo());
            verify(usuarioRepository, times(1)).save(usuarioPrueba);
        }

        @Test
        @DisplayName("Debe activar un usuario existente")
        void activarUsuario_Exitoso() {
            // Arrange
            usuarioPrueba.setActivo(false);
            when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuarioPrueba));

            // Act
            usuarioService.activarUsuario(1L);

            // Assert
            assertTrue(usuarioPrueba.getActivo());
            verify(usuarioRepository, times(1)).save(usuarioPrueba);
        }
    }

    @Nested
    @DisplayName("Pruebas de Operaciones Específicas")
    class OperacionesEspecificasTests {

        @Test
        @DisplayName("Debe retornar el ID de paciente asociado a un usuario ID")
        void buscarPacienteIdPorUsuarioId_Exitoso() {
            // Arrange
            Paciente pacienteMock = mock(Paciente.class);
            when(pacienteMock.getId()).thenReturn(10L);
            when(pacienteRepository.findByUsuarioId(1L)).thenReturn(Optional.of(pacienteMock));

            // Act
            Long pacienteId = usuarioService.buscarPacienteIdPorUsuarioId(1L);

            // Assert
            assertEquals(10L, pacienteId);
        }

        @Test
        @DisplayName("Debe contar la cantidad total de usuarios activos")
        void contarUsuariosActivos_Exitoso() {
            // Arrange
            when(usuarioRepository.countByActivoTrue()).thenReturn(5L);

            // Act
            long cantidad = usuarioService.contarUsuariosActivos();

            // Assert
            assertEquals(5L, cantidad);
            verify(usuarioRepository, times(1)).countByActivoTrue();
        }
    }
}