package com.onePilates.agendamento.solicitacao;

import com.onePilates.agendamento.model.SolicitacaoAgendamento;
import com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SolicitacaoAgendamentoRepository extends JpaRepository<SolicitacaoAgendamento, Long> {

    List<SolicitacaoAgendamento> findByStatusAndDataHoraAfterOrderByDataHoraAsc(StatusSolicitacaoAgendamento status,
                                                                                LocalDateTime agora);

    List<SolicitacaoAgendamento> findByStatusAndDataHoraLessThanEqual(StatusSolicitacaoAgendamento status,
                                                                      LocalDateTime agora);

    List<SolicitacaoAgendamento> findByAlunoIdAndStatusAndDataHoraAfter(Long alunoId, StatusSolicitacaoAgendamento status,
                                                                        LocalDateTime agora);

    List<SolicitacaoAgendamento> findTop30ByAlunoIdOrderByCriadoEmDesc(Long alunoId);

    Optional<SolicitacaoAgendamento> findByIdAndAlunoId(Long id, Long alunoId);
}
