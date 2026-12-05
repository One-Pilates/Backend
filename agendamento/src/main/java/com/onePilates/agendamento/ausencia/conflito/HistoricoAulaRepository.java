package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.model.HistoricoAula;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoAulaRepository extends JpaRepository<HistoricoAula, Long> {

    List<HistoricoAula> findByAgendamentoIdOrderByIdAsc(Long agendamentoId);
}
