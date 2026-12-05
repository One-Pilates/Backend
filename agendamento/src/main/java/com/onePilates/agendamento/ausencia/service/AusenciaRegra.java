package com.onePilates.agendamento.ausencia.service;

import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.enums.DiaSemana;

import java.time.DayOfWeek;
import java.time.LocalDateTime;

/** Quando uma ausência cobre um horário de aula: por período (início e fim inclusive) ou por dias da semana. */
public final class AusenciaRegra {

    private AusenciaRegra() {
    }

    public static boolean cobre(Ausencia ausencia, LocalDateTime dataHora) {
        if (ausencia == null || dataHora == null) {
            return false;
        }
        LocalDateTime inicio = ausencia.getDataInicio();
        LocalDateTime fim = ausencia.getDataFim();
        if (inicio != null && fim != null) {
            return !dataHora.isBefore(inicio) && !dataHora.isAfter(fim);
        }
        if (ausencia.getDiaSemanaInicio() != null && ausencia.getDiaSemanaFim() != null) {
            return noIntervalo(diaSemana(dataHora.getDayOfWeek()), ausencia.getDiaSemanaInicio(), ausencia.getDiaSemanaFim());
        }
        return false;
    }

    static DiaSemana diaSemana(DayOfWeek dia) {
        return switch (dia) {
            case MONDAY -> DiaSemana.SEGUNDA;
            case TUESDAY -> DiaSemana.TERCA;
            case WEDNESDAY -> DiaSemana.QUARTA;
            case THURSDAY -> DiaSemana.QUINTA;
            case FRIDAY -> DiaSemana.SEXTA;
            case SATURDAY -> DiaSemana.SABADO;
            case SUNDAY -> DiaSemana.DOMINGO;
        };
    }

    /** Intervalo pode virar a semana, por exemplo SEXTA a SEGUNDA. A ordem do enum é segunda a domingo. */
    static boolean noIntervalo(DiaSemana dia, DiaSemana inicio, DiaSemana fim) {
        int d = dia.ordinal();
        int i = inicio.ordinal();
        int f = fim.ordinal();
        return i <= f ? d >= i && d <= f : d >= i || d <= f;
    }
}
