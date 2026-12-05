package com.onePilates.agendamento.solicitacao.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

/**
 * Pedido do aluno. Com {@code agendamentoId} é a entrada direta numa turma com vaga; sem ele, é um pedido para a
 * secretaria. {@code professorId} é opcional (preferência do aluno).
 */
public record SolicitarAgendamentoDTO(@NotNull(message = "Escolha a especialidade") Long especialidadeId,
                                      @NotNull(message = "Escolha o horário") LocalDateTime dataHora,
                                      Long professorId,
                                      Long agendamentoId,
                                      @Size(max = 300, message = "A observação pode ter até 300 caracteres") String observacao) {
}
