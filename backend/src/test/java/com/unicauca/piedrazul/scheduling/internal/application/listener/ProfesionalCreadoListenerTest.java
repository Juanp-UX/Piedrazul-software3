package com.unicauca.piedrazul.scheduling.internal.application.listener;

import com.unicauca.piedrazul.scheduling.internal.domain.entity.DisponibilidadSemanal;
import com.unicauca.piedrazul.scheduling.internal.domain.repository.DisponibilidadSemanalRepository;
import com.unicauca.piedrazul.users.events.ProfesionalCreadoEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
class ProfesionalCreadoListenerTest {

    @Mock
    private DisponibilidadSemanalRepository disponibilidadRepository;

    private ProfesionalCreadoListener listener;
    private final List<List<DisponibilidadSemanal>> lotesGuardados = new ArrayList<>();

    @BeforeEach
    void setUp() {
        listener = new ProfesionalCreadoListener(disponibilidadRepository);
        doAnswer(invocation -> {
            Iterable<DisponibilidadSemanal> entidades = invocation.getArgument(0);
            lotesGuardados.add(StreamSupport.stream(entidades.spliterator(), false).toList());
            return entidades;
        }).when(disponibilidadRepository).saveAll(any());
    }

    @Test
    void profesionalCreado_creaDisponibilidadDeLunesAViernesConDuracionIndicada() {
        listener.on(new ProfesionalCreadoEvent(12L, "Dra. Test", 45));

        verify(disponibilidadRepository).saveAll(any());
        assertThat(lotesGuardados).hasSize(1);
        assertThat(lotesGuardados.get(0))
                .extracting(DisponibilidadSemanal::getDiaSemana)
                .containsExactly(1, 2, 3, 4, 5);
        assertThat(lotesGuardados.get(0)).allSatisfy(disponibilidad -> {
            assertThat(disponibilidad.getProfesionalId()).isEqualTo(12L);
            assertThat(disponibilidad.getHoraInicio()).isEqualTo(LocalTime.of(7, 0));
            assertThat(disponibilidad.getHoraFin()).isEqualTo(LocalTime.of(14, 0));
            assertThat(disponibilidad.getDuracionCitaMinutos()).isEqualTo(45);
        });
    }

    @Test
    void duracionNulaOCero_usaTreintaMinutosPorDefecto() {
        listener.on(new ProfesionalCreadoEvent(12L, "Dra. Test", null));
        listener.on(new ProfesionalCreadoEvent(13L, "Dr. Test", 0));

        verify(disponibilidadRepository, times(2)).saveAll(any());
        assertThat(lotesGuardados).hasSize(2);
        assertThat(lotesGuardados)
                .allSatisfy(lote -> assertThat(lote)
                        .allSatisfy(disponibilidad ->
                                assertThat(disponibilidad.getDuracionCitaMinutos()).isEqualTo(30)));
    }
}
