package com.unicauca.piedrazul.users.internal.domain.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProfesionalDefaultsTest {

    @Test
    void profesionalNuevoEstaActivoPorDefecto() {
        assertThat(new Profesional().getActivo()).isTrue();
    }
}
