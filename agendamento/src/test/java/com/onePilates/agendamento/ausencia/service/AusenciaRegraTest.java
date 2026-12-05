package com.onePilates.agendamento.ausencia.service;

import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.enums.DiaSemana;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class AusenciaRegraTest {

    private final LocalDateTime segunda9h = LocalDateTime.of(2026, 12, 7, 9, 0);

    @Test
    void periodoComInicioEFimInclusivos() {
        Ausencia a = new Ausencia();
        a.setDataInicio(segunda9h);
        a.setDataFim(segunda9h.plusHours(2));
        assertThat(AusenciaRegra.cobre(a, segunda9h)).isTrue();
        assertThat(AusenciaRegra.cobre(a, segunda9h.plusHours(2))).isTrue();
        assertThat(AusenciaRegra.cobre(a, segunda9h.minusMinutes(1))).isFalse();
        assertThat(AusenciaRegra.cobre(a, segunda9h.plusHours(3))).isFalse();
    }

    @Test
    void diasDaSemanaInclusiveVirandoASemana() {
        Ausencia a = new Ausencia();
        a.setDiaSemanaInicio(DiaSemana.SEXTA);
        a.setDiaSemanaFim(DiaSemana.SEGUNDA);
        assertThat(AusenciaRegra.cobre(a, segunda9h)).isTrue();
        assertThat(AusenciaRegra.cobre(a, segunda9h.plusDays(1))).isFalse();
        a.setDiaSemanaInicio(DiaSemana.TERCA);
        a.setDiaSemanaFim(DiaSemana.QUINTA);
        assertThat(AusenciaRegra.cobre(a, segunda9h.plusDays(2))).isTrue();
        assertThat(AusenciaRegra.cobre(a, segunda9h)).isFalse();
    }

    @Test
    void semDadosNaoCobre() {
        assertThat(AusenciaRegra.cobre(null, segunda9h)).isFalse();
        assertThat(AusenciaRegra.cobre(new Ausencia(), null)).isFalse();
        assertThat(AusenciaRegra.cobre(new Ausencia(), segunda9h)).isFalse();
        for (DayOfWeek d : DayOfWeek.values()) {
            assertThat(AusenciaRegra.diaSemana(d).ordinal()).isEqualTo(d.getValue() - 1);
        }
    }
}
