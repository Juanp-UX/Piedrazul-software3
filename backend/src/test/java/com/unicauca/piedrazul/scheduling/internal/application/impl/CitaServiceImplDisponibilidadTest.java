package com.unicauca.piedrazul.scheduling.internal.application.impl;

import com.unicauca.piedrazul.scheduling.internal.application.interfaces.IConfiguracionAgendamientoService;
import com.unicauca.piedrazul.scheduling.internal.application.interfaces.IDiaNoDisponibleService;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.Cita;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.DisponibilidadSemanal;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.BloqueoDisponibilidadRepository;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.CitaRepository;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.DisponibilidadSemanalRepository;
import com.unicauca.piedrazul.scheduling.internal.domain.state.CitaEstadoResolver;
import com.unicauca.piedrazul.scheduling.internal.domain.state.EstadoCanceladaHandler;
import com.unicauca.piedrazul.scheduling.internal.domain.state.EstadoCompletadaHandler;
import com.unicauca.piedrazul.scheduling.internal.domain.state.EstadoProgramadaHandler;
import com.unicauca.piedrazul.users.IPacienteService;
import com.unicauca.piedrazul.users.IUsuarioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class CitaServiceImplDisponibilidadTest {

    private static final Long PROFESIONAL_ID = 42L;
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    @Mock
    private CitaRepository citaRepository;
    @Mock
    private DisponibilidadSemanalRepository disponibilidadRepository;
    @Mock
    private BloqueoDisponibilidadRepository bloqueoRepository;
    @Mock
    private IConfiguracionAgendamientoService configuracionService;
    @Mock
    private IDiaNoDisponibleService diaNoDisponibleService;

    private CitaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new CitaServiceImpl(
                citaRepository,
                disponibilidadRepository,
                bloqueoRepository,
                new CitaEstadoResolver(List.of(
                        new EstadoProgramadaHandler(),
                        new EstadoCanceladaHandler(),
                        new EstadoCompletadaHandler())),
                configuracionService,
                diaNoDisponibleService,
                org.mockito.Mockito.mock(IUsuarioService.class),
                org.mockito.Mockito.mock(IPacienteService.class),
                org.mockito.Mockito.mock(ApplicationEventPublisher.class));
    }

    @Test
    void horariosDisponibles_ocultaSlotsQueSeSolapanConCitaProgramada() {
        LocalDate fecha = LocalDate.now(BOGOTA).plusWeeks(1);
        prepararVentana(fecha);
        given(diaNoDisponibleService.esFechaNoDisponible(fecha)).willReturn(false);
        given(disponibilidadRepository.findByProfesionalIdAndDiaSemana(
                PROFESIONAL_ID, diaSemana(fecha)))
                .willReturn(List.of(disponibilidad(fecha, LocalTime.of(8, 0), LocalTime.of(10, 0))));
        given(bloqueoRepository.existeBloqueoEnFecha(eq(PROFESIONAL_ID), any())).willReturn(false);

        ZonedDateTime inicioOcupado = fecha.atTime(8, 0).atZone(BOGOTA);
        Cita citaProgramada = Cita.builder()
                .id(100L)
                .profesionalId(PROFESIONAL_ID)
                .fechaHora(inicioOcupado)
                .duracionMinutos(60)
                .estado(EstadoCita.programada)
                .build();
        given(citaRepository.findByProfesionalIdAndEstadoAndFechaHoraBetween(
                eq(PROFESIONAL_ID), eq(EstadoCita.programada), any(), any()))
                .willReturn(List.of(citaProgramada));

        List<ZonedDateTime> horarios = service.obtenerHorariosDisponibles(PROFESIONAL_ID, fecha);

        assertThat(horarios).containsExactly(
                fecha.atTime(9, 0).atZone(BOGOTA),
                fecha.atTime(9, 30).atZone(BOGOTA));
    }

    @Test
    void horariosDisponibles_fechaFueraDeVentana_retornaListaVaciaSinConsultarDisponibilidad() {
        LocalDate fecha = LocalDate.now(BOGOTA).plusWeeks(6);
        given(configuracionService.obtenerFechaMaximaAgendamiento()).willReturn(fecha.minusDays(1));

        assertThat(service.obtenerHorariosDisponibles(PROFESIONAL_ID, fecha)).isEmpty();

        verify(diaNoDisponibleService, never()).esFechaNoDisponible(any());
        verify(disponibilidadRepository, never())
                .findByProfesionalIdAndDiaSemana(any(), any());
    }

    @Test
    void horariosDisponibles_fechaGlobalmenteBloqueada_retornaListaVacia() {
        LocalDate fecha = LocalDate.now(BOGOTA).plusWeeks(1);
        prepararVentana(fecha);
        given(diaNoDisponibleService.esFechaNoDisponible(fecha)).willReturn(true);

        assertThat(service.obtenerHorariosDisponibles(PROFESIONAL_ID, fecha)).isEmpty();

        verify(disponibilidadRepository, never())
                .findByProfesionalIdAndDiaSemana(any(), any());
    }

    private void prepararVentana(LocalDate fecha) {
        given(configuracionService.obtenerFechaMaximaAgendamiento()).willReturn(fecha.plusDays(30));
    }

    private DisponibilidadSemanal disponibilidad(LocalDate fecha, LocalTime inicio, LocalTime fin) {
        return DisponibilidadSemanal.builder()
                .profesionalId(PROFESIONAL_ID)
                .diaSemana(diaSemana(fecha))
                .horaInicio(inicio)
                .horaFin(fin)
                .duracionCitaMinutos(30)
                .build();
    }

    private int diaSemana(LocalDate fecha) {
        return fecha.getDayOfWeek().getValue() % 7;
    }
}
