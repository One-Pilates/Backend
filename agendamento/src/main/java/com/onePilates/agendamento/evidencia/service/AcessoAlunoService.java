package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

/**
 * Quem pode ver dados de saúde de um aluno: administração sempre; secretaria quando a operação permite;
 * professor só se tem ou teve o aluno em alguma aula.
 */
@Service
public class AcessoAlunoService {

    private final AlunoRepository alunoRepository;
    private final AgendamentoAlunoRepository agendamentoAlunoRepository;

    public AcessoAlunoService(AlunoRepository alunoRepository, AgendamentoAlunoRepository agendamentoAlunoRepository) {
        this.alunoRepository = alunoRepository;
        this.agendamentoAlunoRepository = agendamentoAlunoRepository;
    }

    public Aluno exigirAcesso(Funcionario usuario, Long alunoId, boolean permiteSecretaria) {
        Aluno aluno = alunoRepository.findById(alunoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"));
        Role role = usuario.getRole();
        if (role == Role.ADMINISTRADOR) {
            return aluno;
        }
        if (role == Role.SECRETARIA && permiteSecretaria) {
            return aluno;
        }
        if (role == Role.PROFESSOR
                && agendamentoAlunoRepository.existsByAgendamento_Professor_IdAndAluno_Id(usuario.getId(), alunoId)) {
            return aluno;
        }
        throw new AccessDeniedException("Você não tem acesso aos dados de saúde deste aluno");
    }
}
