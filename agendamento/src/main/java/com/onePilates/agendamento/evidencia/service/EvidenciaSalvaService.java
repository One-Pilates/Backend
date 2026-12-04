package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaResponseDTO;
import com.onePilates.agendamento.evidencia.repository.AlunoEvidenciaSalvaRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.AlunoEvidenciaSalva;
import com.onePilates.agendamento.model.Funcionario;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Estudos guardados na ficha do aluno pelo professor ou pela administração. */
@Service
public class EvidenciaSalvaService {

    private final AlunoEvidenciaSalvaRepository repository;
    private final AcessoAlunoService acessoAlunoService;

    public EvidenciaSalvaService(AlunoEvidenciaSalvaRepository repository, AcessoAlunoService acessoAlunoService) {
        this.repository = repository;
        this.acessoAlunoService = acessoAlunoService;
    }

    public List<EvidenciaSalvaResponseDTO> listar(Long alunoId, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, false);
        return repository.findByAlunoIdOrderBySalvoEmDesc(alunoId).stream().map(EvidenciaSalvaResponseDTO::de).toList();
    }

    @Transactional
    public EvidenciaSalvaResponseDTO salvar(Long alunoId, EvidenciaSalvaRequestDTO dto, Funcionario usuario) {
        Aluno aluno = acessoAlunoService.exigirAcesso(usuario, alunoId, false);
        if (repository.existsByAlunoIdAndLink(alunoId, dto.link())) {
            throw new OperacaoInvalidaException("Este estudo já está salvo na ficha do aluno.");
        }
        AlunoEvidenciaSalva e = new AlunoEvidenciaSalva();
        e.setAluno(aluno);
        e.setTitulo(dto.titulo().trim());
        e.setLink(dto.link().trim());
        e.setTipoReferencia(dto.tipoReferencia());
        e.setAno(dto.ano());
        e.setNota(dto.nota());
        e.setSalvoPor(usuario);
        e.setSalvoEm(LocalDateTime.now());
        return EvidenciaSalvaResponseDTO.de(repository.save(e));
    }

    @Transactional
    public void remover(Long alunoId, Long evidenciaId, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, false);
        AlunoEvidenciaSalva e = repository.findByIdAndAlunoId(evidenciaId, alunoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Estudo salvo não encontrado para este aluno"));
        repository.delete(e);
    }
}
