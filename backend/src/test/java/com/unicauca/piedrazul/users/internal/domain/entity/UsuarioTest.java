package com.unicauca.piedrazul.users.internal.domain.entity;

import org.junit.jupiter.api.Test;

import java.time.ZonedDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class UsuarioTest {

    @Test
    void prePersistInicializaFechaDeCreacionYEstadoActivoPorDefecto() {
        Usuario usuario = new Usuario();
        ZonedDateTime antesDePersistir = ZonedDateTime.now();

        usuario.prePersist();

        assertThat(usuario.getActivo()).isTrue();
        assertThat(usuario.getCreadoEn()).isBetween(antesDePersistir, ZonedDateTime.now());
    }
}
