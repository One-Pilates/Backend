package com.onePilates.agendamento.evidencia.dto;

/** Resultado da tradução do texto do professor para termos clínicos em inglês. */
public record TemaClinicoDTO(String tema, Integer idade, boolean urgencia, boolean semTermoClinico) {

    public static TemaClinicoDTO semTermo() {
        return new TemaClinicoDTO(null, null, false, true);
    }
}
