package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ConflitoAusenciaRepository extends JpaRepository<ConflitoAusencia, Long> {

    Optional<ConflitoAusencia> findFirstByAgendamentoIdAndStatus(Long agendamentoId, StatusConflitoAusencia status);

    List<ConflitoAusencia> findByAgendamentoIdInAndStatus(Collection<Long> agendamentoIds, StatusConflitoAusencia status);

    List<ConflitoAusencia> findByStatusOrderByPrazoAsc(StatusConflitoAusencia status);

    List<ConflitoAusencia> findByAusenciaIdAndStatus(Integer ausenciaId, StatusConflitoAusencia status);

    List<ConflitoAusencia> findByStatusAndPrazoLessThanEqual(StatusConflitoAusencia status, LocalDateTime limite);

    List<ConflitoAusencia> findByStatusAndLembreteEnviadoEmIsNullAndPrazoLessThanEqual(StatusConflitoAusencia status,
                                                                                       LocalDateTime limite);
}
