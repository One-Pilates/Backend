package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AcessoAlunoServiceTest {

    private final AlunoRepository alunoRepository = mock(AlunoRepository.class);
    private final AgendamentoAlunoRepository agendamentoAlunoRepository = mock(AgendamentoAlunoRepository.class);
    private final AcessoAlunoService service = new AcessoAlunoService(alunoRepository, agendamentoAlunoRepository);
    private final Aluno aluno = new Aluno();

    @BeforeEach
    void setUp() {
        aluno.setId(10L);
        when(alunoRepository.findById(10L)).thenReturn(Optional.of(aluno));
    }

    private static Funcionario usuario(Long id, Role role) {
        Professor f = new Professor();
        f.setId(id);
        f.setRole(role);
        return f;
    }

    @Test
    void administradorSempreAcessa() {
        assertThat(service.exigirAcesso(usuario(1L, Role.ADMINISTRADOR), 10L, false)).isSameAs(aluno);
    }

    @Test
    void secretariaSoQuandoPermitido() {
        assertThat(service.exigirAcesso(usuario(2L, Role.SECRETARIA), 10L, true)).isSameAs(aluno);
        assertThatThrownBy(() -> service.exigirAcesso(usuario(2L, Role.SECRETARIA), 10L, false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void professorSoComAlunoEmAula() {
        when(agendamentoAlunoRepository.existsByAgendamento_Professor_IdAndAluno_Id(3L, 10L)).thenReturn(true);
        assertThat(service.exigirAcesso(usuario(3L, Role.PROFESSOR), 10L, false)).isSameAs(aluno);
        assertThatThrownBy(() -> service.exigirAcesso(usuario(4L, Role.PROFESSOR), 10L, false))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void alunoInexistente() {
        assertThatThrownBy(() -> service.exigirAcesso(usuario(1L, Role.ADMINISTRADOR), 99L, false))
                .isInstanceOf(EntidadeNaoEncontradaException.class);
    }
}
