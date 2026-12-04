package com.onePilates.agendamento.evidencia.dto;

public enum StatusPesquisaEvidencia {
    /** Encontrou estudos. */
    OK,
    /** A base não tem estudos para os termos usados. */
    SEM_RESULTADOS,
    /** O texto não tem condição clínica reconhecível; a procedure não foi chamada. */
    SEM_TERMO_CLINICO,
    /** O texto indica sinal de urgência: recomenda avaliação presencial antes de sugerir exercícios. */
    URGENCIA
}
