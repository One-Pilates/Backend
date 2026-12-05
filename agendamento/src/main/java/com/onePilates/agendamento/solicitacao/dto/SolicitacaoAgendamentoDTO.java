package com.onePilates.agendamento.solicitacao.dto;

import com.onePilates.agendamento.model.SolicitacaoAgendamento;
import com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento;

import java.time.LocalDateTime;

public record SolicitacaoAgendamentoDTO(Long id, Long alunoId, String aluno, Long especialidadeId, String especialidade,
                                        Long professorId, String professor, LocalDateTime dataHora, String observacao,
                                        StatusSolicitacaoAgendamento status, Long agendamentoId, LocalDateTime criadoEm,
                                        LocalDateTime respondidoEm, String respondidoPor, String resposta) {

    public static SolicitacaoAgendamentoDTO de(SolicitacaoAgendamento s) {
        return new SolicitacaoAgendamentoDTO(s.getId(), s.getAlunoId(), s.getAlunoNome(), s.getEspecialidadeId(),
                s.getEspecialidadeNome(), s.getProfessorId(), s.getProfessorNome(), s.getDataHora(), s.getObservacao(),
                s.getStatus(), s.getAgendamentoId(), s.getCriadoEm(), s.getRespondidoEm(), s.getRespondidoPor(),
                s.getResposta());
    }
}
