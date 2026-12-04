package com.unicauca.piedrazul.scheduling.integration;

import com.unicauca.piedrazul.scheduling.AgendamientoFacade;
import com.unicauca.piedrazul.scheduling.dto.CitaDTO;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.Cita;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.DisponibilidadSemanal;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import com.unicauca.piedrazul.scheduling.internal.domain.exceptions.HorarioOcupadoException;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.CitaRepository;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.DisponibilidadSemanalRepository;
import com.unicauca.piedrazul.users.IUsuarioService;
import com.unicauca.piedrazul.users.dto.UsuarioDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;

/**
 * Prueba de INTEGRACIÓN del módulo de agendamiento.
 *
 * Qué integra (todo real, sin mocks):
 *   AgendamientoFacade -> CitaServiceImpl -> reglas de disponibilidad -> repositorios JPA -> PostgreSQL.
 *
 * Qué se simula: únicamente la frontera con el módulo de usuarios ({@link IUsuarioService}),
 * porque crear usuarios reales exige Keycloak y eso ya lo cubre la prueba E2E.
 *
 * Requiere un Postgres accesible con las variables DB_* (el mismo que usa el CI).
 */
@SpringBootTest
class AgendamientoCitaIntegrationTest {

    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    @Autowired private AgendamientoFacade agendamiento;
    @Autowired private CitaRepository citaRepository;
    @Autowired private DisponibilidadSemanalRepository disponibilidadRepository;

    @MockitoBean private IUsuarioService usuarioService;

    // IDs aleatorios y altos para no chocar con datos reales de la BD.
    private final long pacienteId = 900_000_000L + ThreadLocalRandom.current().nextInt(99_999_999);
    private final long profesionalId = pacienteId + 1;

    @BeforeEach
    void preparar() {
        given(usuarioService.buscarPorId(anyLong())).willAnswer(inv -> {
            Long id = inv.getArgument(0);
            UsuarioDTO u = new UsuarioDTO();
            u.setId(id);
            u.setNombreCompleto(id == profesionalId ? "Dr. Integración" : "Paciente Integración");
            return u;
        });

        // El profesional atiende todos los días 08:00-12:00 en citas de 30 min.
        for (int dia = 0; dia <= 6; dia++) {
            disponibilidadRepository.save(DisponibilidadSemanal.builder()
                    .profesionalId(profesionalId)
                    .diaSemana(dia)
                    .horaInicio(LocalTime.of(8, 0))
                    .horaFin(LocalTime.of(12, 0))
                    .duracionCitaMinutos(30)
                    .build());
        }
    }

    @AfterEach
    void limpiar() {
        citaRepository.deleteAll(citaRepository.findByProfesionalId(profesionalId));
        disponibilidadRepository.deleteAll(disponibilidadRepository.findByProfesionalId(profesionalId));
    }

    /** Mañana a las 09:00 hora Bogotá: siempre futuro y dentro del horario del profesional. */
    private ZonedDateTime manana0900() {
        return LocalDate.now(BOGOTA).plusDays(1).atTime(9, 0).atZone(BOGOTA);
    }

    private CitaDTO solicitud(ZonedDateTime fechaHora) {
        return CitaDTO.builder()
                .pacienteId(pacienteId)
                .profesionalId(profesionalId)
                .fechaHora(fechaHora)
                .build();
    }

    @Test
    void agendarCita_guardaEnBaseDeDatos_yOcupaElHorario() {
        ZonedDateTime fecha = manana0900();

        // El horario aparece como disponible antes de agendar.
        assertThat(agendamiento.obtenerHorariosDisponibles(profesionalId, fecha.toLocalDate()))
                .anyMatch(h -> h.toInstant().equals(fecha.toInstant()));

        CitaDTO creada = agendamiento.agendarCita(solicitud(fecha));

        // 1) La respuesta del servicio
        assertThat(creada.getId()).isNotNull();
        assertThat(creada.getEstado()).isEqualTo(EstadoCita.programada);

        // 2) Quedó realmente persistida en PostgreSQL
        Cita enBd = citaRepository.findById(creada.getId()).orElseThrow();
        assertThat(enBd.getPacienteId()).isEqualTo(pacienteId);
        assertThat(enBd.getProfesionalId()).isEqualTo(profesionalId);
        assertThat(enBd.getProfesionalNombre()).isEqualTo("Dr. Integración");
        assertThat(enBd.getDuracionMinutos()).isEqualTo(30);
        assertThat(enBd.getFechaHora().toInstant()).isEqualTo(fecha.toInstant());

        // 3) El horario ya no se ofrece como disponible
        assertThat(agendamiento.obtenerHorariosDisponibles(profesionalId, fecha.toLocalDate()))
                .noneMatch(h -> h.toInstant().equals(fecha.toInstant()));

        // 4) Aparece en el listado del paciente
        List<CitaDTO> delPaciente = agendamiento.listarCitasPorPaciente(pacienteId);
        assertThat(delPaciente).extracting(CitaDTO::getId).contains(creada.getId());
    }

    @Test
    void agendarMismoHorarioDosVeces_lanzaHorarioOcupado_yNoDuplicaEnBd() {
        ZonedDateTime fecha = manana0900();
        agendamiento.agendarCita(solicitud(fecha));

        assertThatThrownBy(() -> agendamiento.agendarCita(solicitud(fecha)))
                .isInstanceOf(HorarioOcupadoException.class);

        assertThat(citaRepository.findByProfesionalId(profesionalId)).hasSize(1);
    }

    @Test
    void cancelarCita_liberaElHorarioParaOtroPaciente() {
        ZonedDateTime fecha = manana0900();
        CitaDTO creada = agendamiento.agendarCita(solicitud(fecha));

        CitaDTO cancelada = agendamiento.cancelarCita(creada.getId());
        assertThat(cancelada.getEstado()).isEqualTo(EstadoCita.cancelada);

        // El horario vuelve a estar libre y se puede reservar de nuevo.
        assertThat(agendamiento.obtenerHorariosDisponibles(profesionalId, fecha.toLocalDate()))
                .anyMatch(h -> h.toInstant().equals(fecha.toInstant()));
        CitaDTO nueva = agendamiento.agendarCita(solicitud(fecha));
        assertThat(nueva.getId()).isNotEqualTo(creada.getId());
    }
}
