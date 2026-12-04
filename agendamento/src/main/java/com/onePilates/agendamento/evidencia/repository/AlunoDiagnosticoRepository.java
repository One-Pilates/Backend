package com.onePilates.agendamento.evidencia.repository;

import com.onePilates.agendamento.model.AlunoDiagnostico;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AlunoDiagnosticoRepository extends JpaRepository<AlunoDiagnostico, Long> {

    List<AlunoDiagnostico> findByAlunoIdOrderByAtivoDescDataRegistroDesc(Long alunoId);

    List<AlunoDiagnostico> findByAlunoIdAndAtivoTrueOrderByDataRegistroDesc(Long alunoId);

    Optional<AlunoDiagnostico> findByIdAndAlunoId(Long id, Long alunoId);
}
