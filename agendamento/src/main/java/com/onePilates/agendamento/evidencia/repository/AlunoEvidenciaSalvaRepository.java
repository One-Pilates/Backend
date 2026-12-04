package com.onePilates.agendamento.evidencia.repository;

import com.onePilates.agendamento.model.AlunoEvidenciaSalva;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AlunoEvidenciaSalvaRepository extends JpaRepository<AlunoEvidenciaSalva, Long> {

    List<AlunoEvidenciaSalva> findByAlunoIdOrderBySalvoEmDesc(Long alunoId);

    Optional<AlunoEvidenciaSalva> findByIdAndAlunoId(Long id, Long alunoId);

    boolean existsByAlunoIdAndLink(Long alunoId, String link);
}
