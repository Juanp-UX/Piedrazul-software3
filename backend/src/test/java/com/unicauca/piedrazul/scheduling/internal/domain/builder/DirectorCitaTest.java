package com.unicauca.piedrazul.scheduling.internal.domain.builder;

import com.unicauca.piedrazul.scheduling.internal.domain.entity.Cita;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import com.unicauca.piedrazul.users.dto.UsuarioDTO;
import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

class DirectorCitaTest {

    @Test
    void construirCita_conAmbosBuilders_completaLosDatosYLaFechaDeCreacion() {
        UsuarioDTO paciente = UsuarioDTO.builder()
                .id(5L)
                .nombreCompleto("Ana Paciente")
                .build();
        UsuarioDTO profesional = UsuarioDTO.builder()
                .id(10L)
                .nombreCompleto("Dr. Pérez")
                .build();
        ZonedDateTime fechaHora = ZonedDateTime.parse("2026-12-10T09:00:00-05:00");

        List<Supplier<CitaBuilder>> builders = List.of(
                CitaProgramadaBuilder::new,
                CitaUrgenteBuilder::new
        );

        for (Supplier<CitaBuilder> builderFactory : builders) {
            DirectorCita director = new DirectorCita();
            director.setCitaBuilder(builderFactory.get());
            ZonedDateTime antesDeConstruir = ZonedDateTime.now();

            director.construirCita(paciente, profesional, fechaHora, 30);

            ZonedDateTime despuesDeConstruir = ZonedDateTime.now();
            Cita cita = director.getCita();
            assertThat(cita.getPacienteId()).isEqualTo(5L);
            assertThat(cita.getPacienteNombre()).isEqualTo("Ana Paciente");
            assertThat(cita.getProfesionalId()).isEqualTo(10L);
            assertThat(cita.getProfesionalNombre()).isEqualTo("Dr. Pérez");
            assertThat(cita.getFechaHora()).isEqualTo(fechaHora);
            assertThat(cita.getDuracionMinutos()).isEqualTo(30);
            assertThat(cita.getEstado()).isEqualTo(EstadoCita.programada);
            assertThat(cita.getCreadoEn()).isBetween(antesDeConstruir, despuesDeConstruir);
        }
    }
}
