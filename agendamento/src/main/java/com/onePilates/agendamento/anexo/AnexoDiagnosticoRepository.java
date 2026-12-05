package com.onePilates.agendamento.anexo;

import com.onePilates.agendamento.model.AnexoDiagnostico;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AnexoDiagnosticoRepository extends JpaRepository<AnexoDiagnostico, Long> {

    List<AnexoDiagnostico> findByAlunoIdAndDiagnosticoIdOrderByCriadoEmDesc(Long alunoId, Long diagnosticoId);

    Optional<AnexoDiagnostico> findByIdAndAlunoIdAndDiagnosticoId(Long id, Long alunoId, Long diagnosticoId);

    List<AnexoDiagnostico> findByDiagnosticoId(Long diagnosticoId);

    List<AnexoDiagnostico> findByAlunoId(Long alunoId);

    long countByDiagnosticoId(Long diagnosticoId);
}
