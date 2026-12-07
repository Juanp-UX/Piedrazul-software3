package com.unicauca.piedrazul.scheduling.internal.domain.state;

import com.unicauca.piedrazul.scheduling.internal.domain.entity.Cita;
import com.unicauca.piedrazul.scheduling.internal.domain.entity.enums.EstadoCita;
import com.unicauca.piedrazul.scheduling.internal.domain.exceptions.TransicionEstadoInvalidaException;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EstadoCitaHandlersTest {

    @Test
    void programadaPermiteCancelarYCompletar() {
        EstadoProgramadaHandler handler = new EstadoProgramadaHandler();
        Cita citaCancelable = Cita.builder().estado(EstadoCita.programada).build();
        Cita citaCompletable = Cita.builder().estado(EstadoCita.programada).build();

        handler.cancelar(citaCancelable);
        handler.completar(citaCompletable);

        assertThat(citaCancelable.getEstado()).isEqualTo(EstadoCita.cancelada);
        assertThat(citaCompletable.getEstado()).isEqualTo(EstadoCita.completada);
    }

    @Test
    void canceladaRechazaCualquierTransicion() {
        EstadoCanceladaHandler handler = new EstadoCanceladaHandler();
        Cita cita = Cita.builder().estado(EstadoCita.cancelada).build();

        assertTransitionRejected(() -> handler.cancelar(cita), EstadoCita.cancelada, EstadoCita.cancelada);
        assertTransitionRejected(() -> handler.completar(cita), EstadoCita.cancelada, EstadoCita.completada);
    }

    @Test
    void completadaRechazaCualquierTransicion() {
        EstadoCompletadaHandler handler = new EstadoCompletadaHandler();
        Cita cita = Cita.builder().estado(EstadoCita.completada).build();

        assertTransitionRejected(() -> handler.cancelar(cita), EstadoCita.completada, EstadoCita.cancelada);
        assertTransitionRejected(() -> handler.completar(cita), EstadoCita.completada, EstadoCita.completada);
    }

    private void assertTransitionRejected(
            ThrowingCallable transition,
            EstadoCita estadoActual,
            EstadoCita transicionIntentada
    ) {
        assertThatThrownBy(transition)
                .isInstanceOf(TransicionEstadoInvalidaException.class)
                .satisfies(error -> {
                    TransicionEstadoInvalidaException exception =
                            (TransicionEstadoInvalidaException) error;
                    assertThat(exception.getEstadoActual()).isEqualTo(estadoActual);
                    assertThat(exception.getTransicionIntentada()).isEqualTo(transicionIntentada);
                });
    }
}
