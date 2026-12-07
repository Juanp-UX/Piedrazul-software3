package com.unicauca.piedrazul.scheduling.internal.domain.state;

import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CitaEstadoResolverTest {

    @Test
    void resolve_retornaElHandlerRegistradoParaCadaEstado() {
        EstadoProgramadaHandler programada = new EstadoProgramadaHandler();
        EstadoCanceladaHandler cancelada = new EstadoCanceladaHandler();
        EstadoCompletadaHandler completada = new EstadoCompletadaHandler();
        CitaEstadoResolver resolver = new CitaEstadoResolver(List.of(programada, cancelada, completada));

        assertThat(resolver.resolve(EstadoCita.programada)).isSameAs(programada);
        assertThat(resolver.resolve(EstadoCita.cancelada)).isSameAs(cancelada);
        assertThat(resolver.resolve(EstadoCita.completada)).isSameAs(completada);
    }

    @Test
    void resolve_sinHandlerParaElEstado_fallaExplicitamente() {
        CitaEstadoResolver resolver = new CitaEstadoResolver(List.of());

        assertThatThrownBy(() -> resolver.resolve(EstadoCita.programada))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("programada");
    }
}
