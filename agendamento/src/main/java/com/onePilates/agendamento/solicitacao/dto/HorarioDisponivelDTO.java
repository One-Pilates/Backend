package com.onePilates.agendamento.solicitacao.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Um horário que o aluno pode pegar.
 * <ul>
 *   <li>{@code TURMA}: aula coletiva já marcada e com vaga; o aluno entra direto.</li>
 *   <li>{@code SOLICITAR}: horário livre com professor e sala; vira um pedido para a secretaria confirmar.</li>
 * </ul>
 */
public record HorarioDisponivelDTO(LocalDateTime dataHora, String tipo, Long agendamentoId, Long professorId,
                                   String professor, String sala, Integer vagas, List<ProfessorOpcaoDTO> professores) {

    public static final String TURMA = "TURMA";
    public static final String SOLICITAR = "SOLICITAR";
}
