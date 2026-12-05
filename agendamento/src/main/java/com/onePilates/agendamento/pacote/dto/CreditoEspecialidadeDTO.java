package com.onePilates.agendamento.pacote.dto;

/**
 * Créditos de aula do aluno numa especialidade. O crédito só vale para a própria especialidade.
 *
 * @param restantes saldo do pacote (negativo = aulas além do pacote)
 * @param utilizados créditos gastos em aulas que já aconteceram
 * @param agendados  créditos reservados em aulas futuras
 */
public record CreditoEspecialidadeDTO(Long especialidadeId, String especialidade, int restantes, int utilizados,
                                      int agendados) {
}
