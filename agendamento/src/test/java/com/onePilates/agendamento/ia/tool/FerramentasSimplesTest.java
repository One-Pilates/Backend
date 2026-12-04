package com.onePilates.agendamento.ia.tool;

import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.aluno.service.AlunoService;
import com.onePilates.agendamento.dashboard.dto.ResponsDashSecretariaAdmDTO;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.sala.repository.SalaRepository;
import com.onePilates.agendamento.secretaria.service.SecretariaService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class FerramentasSimplesTest {

    private static final ContextoUsuario ADMIN = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "msg");

    private static Especialidade esp(long id, String nome) {
        Especialidade e = new Especialidade();
        e.setId(id);
        e.setNome(nome);
        return e;
    }

    @Test
    void argumentosTool() {
        assertThat(ArgumentosTool.texto(null)).isEqualTo("-");
        assertThat(ArgumentosTool.texto("a")).isEqualTo("a");
        assertThat(ArgumentosTool.longOpcional(Map.of("x", 3), "x")).isEqualTo(3L);
        assertThat(ArgumentosTool.longOpcional(Map.of("x", " 4 "), "x")).isEqualTo(4L);
        assertThat(ArgumentosTool.longOpcional(Map.of("x", " "), "x")).isNull();
        assertThat(ArgumentosTool.longOpcional(Map.of(), "x")).isNull();
        assertThatThrownBy(() -> ArgumentosTool.longOpcional(Map.of("x", "abc"), "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ArgumentosTool.longObrigatorio(Map.of(), "x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void listarEspecialidades() {
        EspecialidadeRepository repo = mock(EspecialidadeRepository.class);
        when(repo.findAll()).thenReturn(List.of(esp(1, "Pilates")));
        Map<String, Object> r = (Map<String, Object>) new ListarEspecialidadesTool(repo).executar(Map.of(), ADMIN);
        assertThat((List<?>) r.get("especialidades")).hasSize(1);
    }

    @Test
    void listarProfessoresESalas() {
        ProfessorRepository profRepo = mock(ProfessorRepository.class);
        SalaRepository salaRepo = mock(SalaRepository.class);
        Professor p = new Professor();
        p.setId(1L);
        p.setEspecialidades(Set.of(esp(1, null)));
        Sala s = new Sala();
        s.setId(2L);
        s.setNome("Sala 1");
        s.setEspecialidades(Set.of(esp(2, "Funcional")));
        when(profRepo.findAll()).thenReturn(List.of(p));
        when(salaRepo.findAll()).thenReturn(List.of(s));
        Map<String, Object> r = (Map<String, Object>) new ListarProfessoresESalasTool(profRepo, salaRepo).executar(Map.of(), ADMIN);
        List<Map<String, Object>> profs = (List<Map<String, Object>>) r.get("professores");
        assertThat(profs.get(0).get("nome")).isEqualTo("-");
        assertThat((List<?>) r.get("salas")).hasSize(1);
    }

    @Test
    void dashboardGeralLimitaDias() {
        SecretariaService sec = mock(SecretariaService.class);
        ResponsDashSecretariaAdmDTO dash = new ResponsDashSecretariaAdmDTO();
        dash.setAgendamentosPorDias(List.of());
        dash.setQtdSessoesPorProfessor(List.of());
        dash.setQtdDeAlunosAtendidos(4);
        when(sec.respostaDashSecretariaAdm(any())).thenReturn(dash);
        DashboardGeralTool tool = new DashboardGeralTool(sec);
        Map<String, Object> r = (Map<String, Object>) tool.executar(Map.of("dias", 999), ADMIN);
        assertThat(r.get("periodo")).isEqualTo("últimos 365 dias");
        tool.executar(Map.of(), ADMIN);
        verify(sec).respostaDashSecretariaAdm(30);
        assertThat(tool.rolesPermitidas()).containsOnly(Role.ADMINISTRADOR, Role.SECRETARIA);
    }

    @Test
    void atualizarObservacaoAula() {
        AgendamentoService ag = mock(AgendamentoService.class);
        AtualizarObservacaoAulaTool tool = new AtualizarObservacaoAulaTool(ag);
        Map<String, Object> vazio = (Map<String, Object>) tool.executar(
                Map.of("agendamentoId", 1, "alunoId", 2, "observacao", " "), ADMIN);
        assertThat(vazio).containsKey("erro");
        Map<String, Object> ok = (Map<String, Object>) tool.executar(
                Map.of("agendamentoId", 1, "alunoId", 2, "observacao", "dor no joelho"), ADMIN);
        assertThat(ok.get("sucesso")).isEqualTo(true);
        verify(ag).atualizarObservacaoAluno(1L, 2L, "dor no joelho");
    }

    @Test
    void quantidadeFuncionarios() {
        FuncionarioRepository repo = mock(FuncionarioRepository.class);
        when(repo.countByRole(Role.SECRETARIA)).thenReturn(3L);
        when(repo.countByRoleAndStatus(Role.SECRETARIA, true)).thenReturn(2L);
        when(repo.countByRole(Role.PROFESSOR)).thenReturn(5L);
        when(repo.countByRoleAndStatus(Role.PROFESSOR, true)).thenReturn(5L);
        Map<String, Object> r = (Map<String, Object>) new QuantidadeFuncionariosTool(repo).executar(Map.of(), ADMIN);
        assertThat(r.get("totalFuncionarios")).isEqualTo(8L);
        assertThat(r.get("totalAtivos")).isEqualTo(7L);
        assertThat(((Map<String, Long>) r.get("secretarias")).get("inativos")).isEqualTo(1L);
    }

    @Test
    void verObservacoesAluno() {
        AlunoRepository alunoRepo = mock(AlunoRepository.class);
        AgendamentoAlunoRepository aaRepo = mock(AgendamentoAlunoRepository.class);
        VerObservacoesAlunoTool tool = new VerObservacoesAlunoTool(alunoRepo, aaRepo);
        assertThat((Map<String, Object>) tool.executar(Map.of("alunoId", 9), ADMIN)).containsKey("erro");

        Aluno a = new Aluno();
        a.setId(1L);
        a.setNome("Caio");
        Aluno outro = new Aluno();
        outro.setId(2L);
        when(alunoRepo.findById(1L)).thenReturn(Optional.of(a));
        AgendamentoAluno com = vinculo(a, 10L, "obs 1", LocalDateTime.now());
        AgendamentoAluno recente = vinculo(a, 11L, "obs 2", LocalDateTime.now().plusDays(1));
        AgendamentoAluno sem = vinculo(a, 12L, " ", LocalDateTime.now());
        AgendamentoAluno deOutro = vinculo(outro, 13L, "x", LocalDateTime.now());
        when(aaRepo.findAll()).thenReturn(List.of(com, recente, sem, deOutro));
        Map<String, Object> r = (Map<String, Object>) tool.executar(Map.of("alunoId", 1), ADMIN);
        assertThat(r.get("observacaoGeral")).isEqualTo("");
        List<Map<String, Object>> aulas = (List<Map<String, Object>>) r.get("observacoesDasAulas");
        assertThat(aulas).extracting(m -> m.get("agendamentoId")).containsExactly(11L, 10L);
    }

    private static AgendamentoAluno vinculo(Aluno aluno, Long agId, String obs, LocalDateTime quando) {
        Agendamento ag = new Agendamento();
        ag.setId(agId);
        ag.setDataHora(quando);
        AgendamentoAluno aa = new AgendamentoAluno();
        aa.setAluno(aluno);
        aa.setAgendamento(ag);
        aa.setObservacao(obs);
        return aa;
    }

    @Test
    void atualizarObservacaoAlunoAcrescentaOuSubstitui() {
        AlunoRepository alunoRepo = mock(AlunoRepository.class);
        AlunoService alunoService = mock(AlunoService.class);
        AtualizarObservacaoAlunoTool tool = new AtualizarObservacaoAlunoTool(alunoRepo, alunoService);
        assertThat((Map<String, Object>) tool.executar(Map.of("alunoId", 1, "observacao", ""), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("alunoId", 1, "observacao", "x"), ADMIN)).containsKey("erro");

        Aluno a = new Aluno();
        a.setNome("Caio");
        a.setObservacao("antiga");
        when(alunoRepo.findById(1L)).thenReturn(Optional.of(a));
        Map<String, Object> acrescentado = (Map<String, Object>) tool.executar(Map.of("alunoId", 1, "observacao", "nova"), ADMIN);
        assertThat(acrescentado.get("observacaoAtual")).isEqualTo("antiga\nnova");
        Map<String, Object> substituido = (Map<String, Object>) tool.executar(
                Map.of("alunoId", 1, "observacao", "nova", "modo", "substituir"), ADMIN);
        assertThat(substituido.get("observacaoAtual")).isEqualTo("nova");
        verify(alunoService, times(2)).atualizarAluno(eq(1L), any());
    }
}
