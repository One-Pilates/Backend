package com.onePilates.agendamento.evidencia.dto;

/** Exercício sugerido pela IA. estudoApoio é o índice do estudo que a embasa, ou nulo se for sugestão geral. */
public record SugestaoExercicioDTO(
        String nome,
        String descricao,
        String cuidados,
        Integer estudoApoio
) {}
