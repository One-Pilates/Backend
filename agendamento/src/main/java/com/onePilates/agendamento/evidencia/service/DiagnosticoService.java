package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.anexo.AnexoDiagnosticoService;
import com.onePilates.agendamento.evidencia.dto.DiagnosticoRequestDTO;
import com.onePilates.agendamento.evidencia.dto.DiagnosticoResponseDTO;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.Funcionario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Cadastro estruturado dos diagnósticos do aluno (dado sensível; ver AcessoAlunoService). */
@Service
public class DiagnosticoService {

    private final AlunoDiagnosticoRepository repository;
    private final AcessoAlunoService acessoAlunoService;
    private final AnexoDiagnosticoService anexoService;

    public DiagnosticoService(AlunoDiagnosticoRepository repository, AcessoAlunoService acessoAlunoService,
                              AnexoDiagnosticoService anexoService) {
        this.repository = repository;
        this.acessoAlunoService = acessoAlunoService;
        this.anexoService = anexoService;
    }

    public List<DiagnosticoResponseDTO> listar(Long alunoId, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, true);
        return repository.findByAlunoIdOrderByAtivoDescDataRegistroDesc(alunoId).stream()
                .map(DiagnosticoResponseDTO::de).toList();
    }

    @Transactional
    public DiagnosticoResponseDTO criar(Long alunoId, DiagnosticoRequestDTO dto, Funcionario usuario) {
        Aluno aluno = acessoAlunoService.exigirAcesso(usuario, alunoId, true);
        AlunoDiagnostico d = new AlunoDiagnostico();
        d.setAluno(aluno);
        aplicar(d, dto);
        d.setAtivo(dto.ativo() == null || dto.ativo());
        d.setDataRegistro(LocalDateTime.now());
        d.setRegistradoPor(usuario);
        return DiagnosticoResponseDTO.de(repository.save(d));
    }

    @Transactional
    public DiagnosticoResponseDTO atualizar(Long alunoId, Long diagnosticoId, DiagnosticoRequestDTO dto, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, true);
        AlunoDiagnostico d = buscar(alunoId, diagnosticoId);
        aplicar(d, dto);
        if (dto.ativo() != null) {
            d.setAtivo(dto.ativo());
        }
        d.setDataAtualizacao(LocalDateTime.now());
        return DiagnosticoResponseDTO.de(repository.save(d));
    }

    @Transactional
    public void excluir(Long alunoId, Long diagnosticoId, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, true);
        AlunoDiagnostico d = buscar(alunoId, diagnosticoId);
        anexoService.removerDoDiagnostico(d.getId());
        repository.delete(d);
    }

    private AlunoDiagnostico buscar(Long alunoId, Long diagnosticoId) {
        return repository.findByIdAndAlunoId(diagnosticoId, alunoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Diagnóstico não encontrado para este aluno"));
    }

    private static void aplicar(AlunoDiagnostico d, DiagnosticoRequestDTO dto) {
        d.setCondicao(dto.condicao().trim());
        d.setRegiaoCorporal(dto.regiaoCorporal());
        d.setDescricao(dto.descricao() == null || dto.descricao().isBlank() ? null : dto.descricao().trim());
        d.setOrigem(dto.origem());
    }
}
