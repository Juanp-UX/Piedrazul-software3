package com.unicauca.piedrazul.scheduling.internal.domain.entity;

import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.TipoDiaNoDisponible;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DomainEntityDefaultsTest {

    @Test
    void citaNuevaIniciaProgramada() {
        assertThat(new Cita().getEstado()).isEqualTo(EstadoCita.programada);
    }

    @Test
    void disponibilidadSemanalNuevaUsaCitasDeTreintaMinutos() {
        assertThat(new DisponibilidadSemanal().getDuracionCitaMinutos()).isEqualTo(30);
    }

    @Test
    void configuracionNuevaHabilitaCuatroSemanas() {
        assertThat(new ConfiguracionAgendamiento().getSemanasHabilitadas()).isEqualTo(4);
    }

    @Test
    void diaNoDisponibleNuevoEsUnBloqueoManual() {
        assertThat(new DiaNoDisponible().getTipo()).isEqualTo(TipoDiaNoDisponible.BLOQUEO_MANUAL);
    }
}
