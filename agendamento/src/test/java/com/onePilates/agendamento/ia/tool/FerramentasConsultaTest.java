package com.onePilates.agendamento.ia.tool;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.dto.AgendamentoResponseDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.dashboard.dto.RespostaDashProfessoraDTO;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.professor.dto.KPIsProfessorDTO;
import com.onePilates.agendamento.professor.service.ProfessorService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class FerramentasConsultaTest {

    private static final ContextoUsuario ADMIN = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "m");
    private static final ContextoUsuario PROF = new ContextoUsuario(3L, "Prof", Role.PROFESSOR, "m");

    static LocalDateTime proximaTercaAs10() {
        return LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.TUESDAY)).atTime(10, 0);
    }

    private static Aluno aluno(long id, String nome, Boolean ativo, LocalDate nasc) {
        Aluno a = new Aluno();
        a.setId(id);
        a.setNome(nome);
        a.setStatus(ativo);
        a.setDataNascimento(nasc);
        return a;
    }

    private static Agendamento aula(long id, LocalDateTime quando, Professor p, Aluno... alunos) {
        Agendamento ag = new Agendamento();
        ag.setId(id);
        ag.setDataHora(quando);
        ag.setProfessor(p);
        Set<AgendamentoAluno> vs = new java.util.HashSet<>();
        for (Aluno a : alunos) {
            AgendamentoAluno v = new AgendamentoAluno();
            v.setAluno(a);
            vs.add(v);
        }
        ag.setAgendamentoAlunos(vs);
        return ag;
    }

    private static Professor prof(long id, String nome) {
        Professor p = new Professor();
        p.setId(id);
        p.setNome(nome);
        return p;
    }

    @Test
    void listarProximosAgendamentos() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        ListarProximosAgendamentosTool tool = new ListarProximosAgendamentosTool(repo);
        assertThat((Map<String, Object>) tool.executar(Map.of(), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("alunoId", 1, "professorId", 2), ADMIN)).containsKey("erro");

        Aluno a = aluno(1, "Ana", true, null);
        Professor p = prof(2, "Bruno");
        Agendamento a1 = aula(10, LocalDateTime.now().plusDays(2), p, a);
        Sala s = new Sala();
        s.setNome("S1");
        a1.setSala(s);
        Especialidade e = new Especialidade();
        e.setNome("Pilates");
        a1.setEspecialidade(e);
        Agendamento a2 = aula(11, LocalDateTime.now().plusDays(1), null, a);
        Agendamento a3 = aula(12, LocalDateTime.now().plusDays(3), prof(9, "X"));
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(a1, a2, a3));

        Map<String, Object> porAluno = (Map<String, Object>) tool.executar(Map.of("alunoId", 1, "limite", 1), ADMIN);
        List<Map<String, Object>> aulas = (List<Map<String, Object>>) porAluno.get("proximasAulas");
        assertThat(aulas).hasSize(1);
        assertThat(aulas.get(0).get("id")).isEqualTo(11L);
        assertThat(porAluno.get("totalNosProximos180Dias")).isEqualTo(2);

        Map<String, Object> porProf = (Map<String, Object>) tool.executar(Map.of("professorId", 2), ADMIN);
        List<Map<String, Object>> doProf = (List<Map<String, Object>>) porProf.get("proximasAulas");
        assertThat(doProf).hasSize(1);
        assertThat(doProf.get(0).get("sala")).isEqualTo("S1");
    }

    @Test
    void listarAgendamentos() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        ListarAgendamentosTool tool = new ListarAgendamentosTool(repo);
        assertThat((Map<String, Object>) tool.executar(Map.of("dataInicio", "x"), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("dataInicio", "2026-12-10", "dataFim", "2026-12-01"), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("dataInicio", "2026-01-01", "dataFim", "2026-03-01"), ADMIN)).containsKey("erro");

        Aluno a = aluno(1, "Ana", true, null);
        Agendamento a1 = aula(10, LocalDateTime.of(2026, 12, 1, 9, 0), prof(2, "B"), a);
        Agendamento a2 = aula(11, LocalDateTime.of(2026, 12, 1, 8, 0), null);
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(a1, a2));
        Map<String, Object> todos = (Map<String, Object>) tool.executar(Map.of("data", "2026-12-01"), ADMIN);
        assertThat(todos.get("total")).isEqualTo(2);
        Map<String, Object> filtrado = (Map<String, Object>) tool.executar(
                Map.of("dataInicio", "2026-12-01", "dataFim", "2026-12-02", "professorId", 2, "alunoId", 1), ADMIN);
        assertThat(filtrado.get("total")).isEqualTo(1);
    }

    @Test
    void estatisticasAlunos() {
        AlunoRepository repo = mock(AlunoRepository.class);
        EstatisticasAlunosTool tool = new EstatisticasAlunosTool(repo);
        when(repo.findAll()).thenReturn(List.of());
        assertThat((Map<String, Object>) tool.executar(Map.of(), ADMIN)).containsKey("observacao");

        LocalDate hoje = LocalDate.now();
        when(repo.findAll()).thenReturn(List.of(
                aluno(1, "A", true, hoje.minusYears(30)),
                aluno(2, "B", false, hoje.minusYears(50)),
                aluno(3, "C", true, null),
                aluno(4, "D", true, hoje.plusDays(5))));
        Map<String, Object> todos = (Map<String, Object>) tool.executar(Map.of(), ADMIN);
        assertThat(todos.get("alunosAtivos")).isEqualTo(3L);
        assertThat(todos.get("mediaIdade")).isEqualTo(40.0);
        Map<String, Object> ativos = (Map<String, Object>) tool.executar(Map.of("apenasAtivos", true), ADMIN);
        assertThat(ativos.get("idadeMaxima")).isEqualTo(30);
    }

    @Test
    void dashboardProfessor() {
        ProfessorService service = mock(ProfessorService.class);
        KPIsProfessorDTO k = new KPIsProfessorDTO();
        when(service.respostaDashProfessora(any(), any())).thenReturn(new RespostaDashProfessoraDTO(new ArrayList<>(), new ArrayList<>(), k));
        DashboardProfessorTool tool = new DashboardProfessorTool(service);
        assertThat((Map<String, Object>) tool.executar(Map.of("professorId", 4), PROF)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of(), ADMIN)).containsKey("erro");
        Map<String, Object> proprio = (Map<String, Object>) tool.executar(Map.of("dias", 0), PROF);
        assertThat(proprio.get("professorId")).isEqualTo(3L);
        verify(service).respostaDashProfessora(3L, 1);
        tool.executar(Map.of("professorId", 4), ADMIN);
        verify(service).respostaDashProfessora(4L, 30);
    }

    @Test
    void editarAgendamento() {
        AgendamentoService service = mock(AgendamentoService.class);
        EditarAgendamentoTool tool = new EditarAgendamentoTool(service);
        assertThat((Map<String, Object>) tool.executar(Map.of("agendamentoId", 0), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("agendamentoId", 1, "dataHora", "ontem"), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("agendamentoId", 1, "dataHora", "2020-01-01T10:00"), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("agendamentoId", 1), ADMIN)).containsKey("erro");

        AgendamentoResponseDTO depois = new AgendamentoResponseDTO();
        depois.setId(1L);
        when(service.atualizarAgendamento(eq(1L), any())).thenReturn(depois);
        Map<String, Object> ok = (Map<String, Object>) tool.executar(
                Map.of("agendamentoId", 1, "dataHora", proximaTercaAs10().toString(), "salaId", 2), ADMIN);
        assertThat(ok.get("sucesso")).isEqualTo(true);
        ArgumentCaptor<AgendamentoDTO> dto = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(service).atualizarAgendamento(eq(1L), dto.capture());
        assertThat(dto.getValue().getSalaId()).isEqualTo(2L);
    }

    @Test
    void buscarAlunos() {
        AlunoRepository repo = mock(AlunoRepository.class);
        BuscarAlunosTool tool = new BuscarAlunosTool(repo);
        assertThat((Map<String, Object>) tool.executar(Map.of(), ADMIN)).containsKey("erro");
        when(repo.findAll()).thenReturn(List.of(
                aluno(1, "João Lima", true, null),
                aluno(2, "João Lima Souza", true, null),
                aluno(3, "Maria Palimar", false, null),
                aluno(4, null, true, null),
                aluno(5, "Ana Paula", true, null),
                aluno(6, "Ana Pereira", true, null)));

        Map<String, Object> exato = (Map<String, Object>) tool.executar(Map.of("nome", "Joao Lima"), ADMIN);
        assertThat(exato.get("encontrado")).isEqualTo(true);
        Map<String, Object> ambiguo = (Map<String, Object>) tool.executar(Map.of("nome", "Ana"), ADMIN);
        assertThat(ambiguo.get("encontrado")).isEqualTo(false);
        Map<String, Object> nenhum = (Map<String, Object>) tool.executar(Map.of("nome", "lima palimar"), ADMIN);
        assertThat(nenhum.get("encontrado")).isEqualTo(false);
        Map<String, Object> unico = (Map<String, Object>) tool.executar(Map.of("nome", "palimar"), ADMIN);
        assertThat(unico.get("encontrado")).isEqualTo(true);
        Map<String, Object> lista = (Map<String, Object>) tool.executar(Map.of("nome", "ana", "listar", true), ADMIN);
        assertThat(lista.get("total")).isEqualTo(2);
    }

    @Test
    void metadadosDeTodasAsFerramentas() {
        List<FerramentaIA> todas = List.of(
                new ListarEspecialidadesTool(null), new ListarProfessoresESalasTool(null, null),
                new DashboardGeralTool(null), new AtualizarObservacaoAulaTool(null),
                new QuantidadeFuncionariosTool(null), new VerObservacoesAlunoTool(null, null),
                new AtualizarObservacaoAlunoTool(null, null), new ListarProximosAgendamentosTool(null),
                new ListarAgendamentosTool(null), new EstatisticasAlunosTool(null),
                new DashboardProfessorTool(null), new EditarAgendamentoTool(null), new BuscarAlunosTool(null),
                new BuscarEvidenciasTool(null, null));
        Map<String, Integer> nomes = new HashMap<>();
        for (FerramentaIA f : todas) {
            assertThat(f.nome()).isNotBlank();
            assertThat(f.descricao()).isNotBlank();
            assertThat(f.parametros()).containsEntry("type", "object");
            assertThat(f.rolesPermitidas()).isNotEmpty().doesNotContain(Role.ALUNO);
            nomes.merge(f.nome(), 1, Integer::sum);
        }
        assertThat(nomes.values()).containsOnly(1);
    }
}
