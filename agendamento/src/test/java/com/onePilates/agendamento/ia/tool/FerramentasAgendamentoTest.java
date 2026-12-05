package com.onePilates.agendamento.ia.tool;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.ausencia.dto.AusenciaDTO;
import com.onePilates.agendamento.ausencia.dto.AusenciaResponseDTO;
import com.onePilates.agendamento.ausencia.service.AusenciaService;
import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.dto.StatusPesquisaEvidencia;
import com.onePilates.agendamento.evidencia.dto.SugestaoExercicioDTO;
import com.onePilates.agendamento.evidencia.service.EvidenciaService;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.exception.ValidacaoMultiplaException;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.DiaSemana;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class FerramentasAgendamentoTest {

    private static final ContextoUsuario ADMIN = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "crie a aula");
    private static final ContextoUsuario PROF = new ContextoUsuario(3L, "Prof", Role.PROFESSOR, "minhas ausências");

    private static LocalDate proximo(DayOfWeek dia) {
        return LocalDate.now().with(TemporalAdjusters.next(dia));
    }

    private static LeituraTransacional leituraDireta() {
        LeituraTransacional leitura = mock(LeituraTransacional.class);
        when(leitura.ler(any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(0)).get());
        return leitura;
    }

    private static Agendamento aulaCompleta(long id, LocalDateTime quando, long profId, long salaId, String... alunos) {
        Professor p = new Professor();
        p.setId(profId);
        p.setNome("Prof " + profId);
        Sala s = new Sala();
        s.setId(salaId);
        s.setNome("Sala " + salaId);
        Especialidade e = new Especialidade();
        e.setId(1L);
        e.setNome("Pilates");
        Agendamento ag = new Agendamento();
        ag.setId(id);
        ag.setDataHora(quando);
        ag.setProfessor(p);
        ag.setSala(s);
        ag.setEspecialidade(e);
        Set<AgendamentoAluno> vs = new HashSet<>();
        long alunoId = 100;
        for (String nome : alunos) {
            Aluno a = new Aluno();
            a.setId(alunoId++);
            a.setNome(nome);
            AgendamentoAluno v = new AgendamentoAluno();
            v.setAluno(a);
            vs.add(v);
        }
        ag.setAgendamentoAlunos(vs);
        return ag;
    }

    private static Map<String, Object> argsAula(Object dataHora) {
        Map<String, Object> a = new HashMap<>();
        a.put("dataHora", dataHora);
        a.put("professorId", 2);
        a.put("salaId", 3);
        a.put("especialidadeId", 4);
        a.put("alunoIds", List.of(7, "8"));
        return a;
    }

    // ------------------------------------------------------------------ criar_agendamento

    @Test
    void criarAgendamentoComSucessoRecarregaEmLeitura() {
        AgendamentoService service = mock(AgendamentoService.class);
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        CriarAgendamentoTool tool = new CriarAgendamentoTool(service, repo, leituraDireta());
        LocalDateTime quando = proximo(DayOfWeek.TUESDAY).atTime(10, 0);
        Agendamento criado = aulaCompleta(50L, quando, 2, 3, "Ana");
        when(service.criarAgendamento(any())).thenReturn(criado);
        when(repo.findById(50L)).thenReturn(Optional.of(criado));
        when(service.avisosDePacote(any(Agendamento.class))).thenReturn(List.of("Ana com saldo baixo"));

        Map<String, Object> r = (Map<String, Object>) tool.executar(argsAula(quando.toString()), ADMIN);

        assertThat(r).containsEntry("sucesso", true).containsEntry("agendamentoId", 50L)
                .containsEntry("professor", "Prof 2").containsEntry("sala", "Sala 3")
                .containsEntry("especialidade", "Pilates");
        assertThat((List<String>) r.get("alunos")).containsExactly("Ana");
        assertThat((List<String>) r.get("avisosPacote")).containsExactly("Ana com saldo baixo");
        ArgumentCaptor<AgendamentoDTO> dto = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(service).criarAgendamento(dto.capture());
        assertThat(dto.getValue().getAlunoIds()).containsExactlyInAnyOrder(7L, 8L);
        assertThat(tool.nome()).isEqualTo("criar_agendamento");
    }

    @Test
    void criarAgendamentoRecusaEntradasInvalidas() {
        AgendamentoService service = mock(AgendamentoService.class);
        CriarAgendamentoTool tool = new CriarAgendamentoTool(service, mock(AgendamentoRepository.class), leituraDireta());
        LocalDateTime quando = proximo(DayOfWeek.TUESDAY).atTime(10, 0);

        assertThat((Map<String, Object>) tool.executar(argsAula("amanhã"), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(argsAula(proximo(DayOfWeek.SATURDAY).atTime(10, 0).toString()), ADMIN))
                .containsKey("erro");

        Map<String, Object> idInvalido = argsAula(quando.toString());
        idInvalido.put("salaId", 0);
        assertThat((Map<String, Object>) tool.executar(idInvalido, ADMIN)).containsKey("erro");

        Map<String, Object> semAlunos = argsAula(quando.toString());
        semAlunos.put("alunoIds", List.of());
        assertThat((Map<String, Object>) tool.executar(semAlunos, ADMIN)).containsKey("erro");

        verifyNoInteractions(service);
    }

    // ------------------------------------------------------------------ minhas_ausencias

    private static AusenciaResponseDTO ausencia(int id, LocalDateTime inicio, LocalDateTime fim) {
        AusenciaResponseDTO a = new AusenciaResponseDTO();
        a.setId(id);
        a.setDataInicio(inicio);
        a.setDataFim(fim);
        a.setMotivo("Curso");
        return a;
    }

    @Test
    void minhasAusenciasListaECancelaSomenteAsDoProfessor() {
        AusenciaService service = mock(AusenciaService.class);
        MinhasAusenciasTool tool = new MinhasAusenciasTool(service);
        LocalDateTime d = proximo(DayOfWeek.MONDAY).atStartOfDay();
        when(service.listarPorProfessor(3L)).thenReturn(List.of(ausencia(9, d, d.plusHours(8))));

        Map<String, Object> lista = (Map<String, Object>) tool.executar(Map.of("acao", "listar"), PROF);
        assertThat((List<Map<String, Object>>) lista.get("ausencias")).hasSize(1);

        assertThat((Map<String, Object>) tool.executar(Map.of("acao", "cancelar", "ausenciaId", 99), PROF))
                .containsKey("erro");
        verify(service, never()).deletarAusencia(any(), anyBoolean());

        Map<String, Object> ok = (Map<String, Object>) tool.executar(Map.of("acao", "cancelar", "ausenciaId", 9), PROF);
        assertThat(ok).containsEntry("sucesso", true).containsEntry("ausenciaCancelada", 9L);
        verify(service).deletarAusencia(9, true);

        assertThat((Map<String, Object>) tool.executar(Map.of("acao", "apagar_tudo"), PROF)).containsKey("erro");
        assertThat(tool.rolesPermitidas()).contains(Role.PROFESSOR);
    }

    @Test
    void minhasAusenciasRegistraComValidacoes() {
        AusenciaService service = mock(AusenciaService.class);
        MinhasAusenciasTool tool = new MinhasAusenciasTool(service);
        LocalDate segunda = proximo(DayOfWeek.MONDAY);
        when(service.listarPorProfessor(3L)).thenReturn(new ArrayList<>(List.of(
                ausencia(1, segunda.plusDays(14).atStartOfDay(), segunda.plusDays(15).atTime(23, 59)),
                ausencia(2, null, null))));

        Map<String, Object> semMotivo = new HashMap<>(Map.of("acao", "registrar", "dataInicio", segunda.toString()));
        assertThat((Map<String, Object>) tool.executar(semMotivo, PROF)).containsEntry("erro", "Informe o motivo da ausência");

        Map<String, Object> semData = new HashMap<>(Map.of("acao", "registrar", "motivo", "Médico"));
        assertThat((Map<String, Object>) tool.executar(semData, PROF)).containsKey("erro");

        Map<String, Object> invertida = new HashMap<>(Map.of("acao", "registrar", "motivo", "Médico",
                "dataInicio", segunda.plusDays(2).toString(), "dataFim", segunda.toString()));
        assertThat((Map<String, Object>) tool.executar(invertida, PROF)).containsKey("erro");

        Map<String, Object> passada = new HashMap<>(Map.of("acao", "registrar", "motivo", "Médico",
                "dataInicio", "2020-01-06"));
        assertThat((Map<String, Object>) tool.executar(passada, PROF))
                .containsEntry("erro", "A ausência não pode estar totalmente no passado");

        Map<String, Object> sobreposta = new HashMap<>(Map.of("acao", "registrar", "motivo", "Médico",
                "dataInicio", segunda.plusDays(15).atTime(9, 0).toString()));
        assertThat((String) ((Map<String, Object>) tool.executar(sobreposta, PROF)).get("erro")).contains("sobrepõe");

        AusenciaResponseDTO criada = ausencia(30, segunda.atStartOfDay(), segunda.plusDays(6).atTime(23, 59));
        when(service.registrarAusencia(any(), eq(true))).thenReturn(criada);
        Map<String, Object> valida = new HashMap<>(Map.of("acao", "registrar", "motivo", "Congresso",
                "dataInicio", segunda.toString(), "dataFim", segunda.plusDays(6).toString()));
        Map<String, Object> r = (Map<String, Object>) tool.executar(valida, PROF);

        assertThat(r).containsEntry("sucesso", true).containsEntry("id", 30);
        ArgumentCaptor<AusenciaDTO> dto = ArgumentCaptor.forClass(AusenciaDTO.class);
        verify(service).registrarAusencia(dto.capture(), eq(true));
        assertThat(dto.getValue().getProfessorId()).isEqualTo(3L);
        assertThat(dto.getValue().getDiaSemanaInicio()).isEqualTo(DiaSemana.SEGUNDA);
        assertThat(dto.getValue().getDiaSemanaFim()).isEqualTo(DiaSemana.DOMINGO);
        assertThat(dto.getValue().getDataFim()).isEqualTo(segunda.plusDays(6).atTime(23, 59));
    }

    @Test
    void minhasAusenciasMapeiaTodosOsDiasDaSemana() {
        AusenciaService service = mock(AusenciaService.class);
        MinhasAusenciasTool tool = new MinhasAusenciasTool(service);
        when(service.listarPorProfessor(3L)).thenReturn(List.of());
        when(service.registrarAusencia(any(), eq(true))).thenAnswer(inv -> {
            AusenciaDTO d = inv.getArgument(0);
            return ausencia(1, d.getDataInicio(), d.getDataFim());
        });
        LocalDate base = proximo(DayOfWeek.MONDAY).plusWeeks(1);
        List<DiaSemana> vistos = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            String dia = base.plusDays(i).atTime(9, 0).toString();
            tool.executar(new HashMap<>(Map.of("acao", "registrar", "motivo", "x", "dataInicio", dia, "dataFim", dia)), PROF);
        }
        ArgumentCaptor<AusenciaDTO> dto = ArgumentCaptor.forClass(AusenciaDTO.class);
        verify(service, times(7)).registrarAusencia(dto.capture(), eq(true));
        dto.getAllValues().forEach(d -> vistos.add(d.getDiaSemanaInicio()));
        assertThat(vistos).containsExactly(DiaSemana.values());
    }

    // ------------------------------------------------------------------ excluir_agendamentos

    @Test
    void excluirAgendamentosValidaFiltros() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        AgendamentoService service = mock(AgendamentoService.class);
        ExcluirAgendamentosTool tool = new ExcluirAgendamentosTool(repo, service, leituraDireta());

        assertThat((String) ((Map<String, Object>) tool.executar(Map.of(), ADMIN)).get("erro")).contains("filtro");
        assertThat((Map<String, Object>) tool.executar(Map.of("dataInicio", "ontem"), ADMIN)).containsKey("erro");
        LocalDate d = proximo(DayOfWeek.MONDAY);
        assertThat((String) ((Map<String, Object>) tool.executar(
                Map.of("dataInicio", d.plusDays(3).toString(), "dataFim", d.toString()), ADMIN)).get("erro"))
                .contains("anterior");

        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of());
        assertThat((String) ((Map<String, Object>) tool.executar(Map.of("dataFim", d.toString()), ADMIN)).get("erro"))
                .contains("Nenhuma aula");

        List<Agendamento> muitas = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            muitas.add(aulaCompleta(i, d.atTime(8, 0).plusHours(i), 2, 3, "A" + i));
        }
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(muitas);
        assertThat((String) ((Map<String, Object>) tool.executar(Map.of("professorId", 2), ADMIN)).get("erro"))
                .contains("limite");
        verifyNoInteractions(service);
    }

    @Test
    void excluirAgendamentosMostraPreviaSemConfirmacaoDoUsuario() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        AgendamentoService service = mock(AgendamentoService.class);
        ExcluirAgendamentosTool tool = new ExcluirAgendamentosTool(repo, service, leituraDireta());
        LocalDate d = proximo(DayOfWeek.WEDNESDAY);
        Agendamento a1 = aulaCompleta(1, d.atTime(9, 0), 2, 3, "Ana");
        Agendamento outroProf = aulaCompleta(2, d.atTime(10, 0), 5, 3, "Bia");
        Agendamento semSala = aulaCompleta(3, d.atTime(11, 0), 2, 3, "Caio");
        semSala.setSala(null);
        semSala.setEspecialidade(null);
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(semSala, outroProf, a1));

        ContextoUsuario semConfirmar = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "exclua as aulas da prof 2");
        Map<String, Object> r = (Map<String, Object>) tool.executar(
                Map.of("professorId", 2, "dataInicio", d.toString(), "confirmado", true), semConfirmar);

        assertThat(r).containsEntry("previa", true).containsEntry("total", 2);
        List<Map<String, Object>> aulas = (List<Map<String, Object>>) r.get("aulas");
        assertThat(aulas).extracting(m -> m.get("id")).containsExactly(1L, 3L);
        assertThat(aulas.get(1)).containsEntry("sala", "-").containsEntry("especialidade", "-");
        verifyNoInteractions(service);
    }

    @Test
    void excluirAgendamentosExcluiComConfirmacaoERegistraFalhas() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        AgendamentoService service = mock(AgendamentoService.class);
        ExcluirAgendamentosTool tool = new ExcluirAgendamentosTool(repo, service, leituraDireta());
        LocalDate d = proximo(DayOfWeek.THURSDAY);
        Agendamento a1 = aulaCompleta(1, d.atTime(9, 0), 2, 3, "Ana");
        Agendamento a2 = aulaCompleta(2, d.atTime(10, 0), 2, 4, "Bia");
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(a1, a2));
        doThrow(new OperacaoInvalidaException("não pode")).when(service).excluirAgendamento(2L);

        ContextoUsuario confirmou = new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "Sim, confirmo a exclusão");
        Map<String, Object> r = (Map<String, Object>) tool.executar(
                Map.of("alunoId", 100, "salaId", 3, "agendamentoId", 1, "confirmado", "true"), confirmou);

        assertThat(r).containsEntry("sucesso", true);
        assertThat((List<Long>) r.get("excluidas")).containsExactly(1L);
        verify(service).excluirAgendamento(1L);

        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(a2));
        Map<String, Object> falhou = (Map<String, Object>) tool.executar(
                Map.of("agendamentoId", 2, "confirmado", true),
                new ContextoUsuario(1L, "Admin", Role.ADMINISTRADOR, "pode excluir"));
        assertThat(falhou).containsEntry("sucesso", false);
        assertThat((List<Map<String, Object>>) falhou.get("falhas")).singleElement()
                .satisfies(f -> assertThat(f).containsEntry("erro", "não pode"));

        Map<String, Object> semMensagem = (Map<String, Object>) tool.executar(
                Map.of("agendamentoId", 2, "confirmado", true), new ContextoUsuario(1L, "A", Role.ADMINISTRADOR, null));
        assertThat(semMensagem).containsEntry("previa", true);
    }

    // ------------------------------------------------------------------ criar_agendamentos_diarios

    private static Map<String, Object> argsSerie(String horario, LocalDate inicio, LocalDate fim) {
        Map<String, Object> a = new HashMap<>();
        a.put("horario", horario);
        a.put("dataInicio", inicio.toString());
        a.put("dataFim", fim.toString());
        a.put("professorId", 2);
        a.put("salaId", 3);
        a.put("especialidadeId", 4);
        a.put("alunoIds", List.of(7));
        return a;
    }

    @Test
    void criarAgendamentosDiariosValidaEntradas() {
        AgendamentoService service = mock(AgendamentoService.class);
        CriarAgendamentosDiariosTool tool = new CriarAgendamentosDiariosTool(service);
        LocalDate seg = proximo(DayOfWeek.MONDAY);

        assertThat((Map<String, Object>) tool.executar(argsSerie("dez horas", seg, seg), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(argsSerie("21:00", seg, seg), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(argsSerie("10:00", seg, seg.minusDays(1)), ADMIN)).containsKey("erro");
        assertThat((String) ((Map<String, Object>) tool.executar(argsSerie("10:00", seg, seg.plusMonths(7)), ADMIN))
                .get("erro")).contains("6 meses");

        Map<String, Object> idRuim = argsSerie("10:00", seg, seg);
        idRuim.put("professorId", -1);
        assertThat((Map<String, Object>) tool.executar(idRuim, ADMIN)).containsKey("erro");

        Map<String, Object> semAlunos = argsSerie("10:00", seg, seg);
        semAlunos.put("alunoIds", "nenhum");
        assertThat((Map<String, Object>) tool.executar(semAlunos, ADMIN)).containsKey("erro");

        LocalDate sab = proximo(DayOfWeek.SATURDAY);
        assertThat((String) ((Map<String, Object>) tool.executar(argsSerie("10:00", sab, sab.plusDays(1)), ADMIN))
                .get("erro")).contains("sábados e domingos");
        verifyNoInteractions(service);
    }

    @Test
    void criarAgendamentosDiariosPulaFimDeSemanaEAgrupaFalhas() {
        AgendamentoService service = mock(AgendamentoService.class);
        CriarAgendamentosDiariosTool tool = new CriarAgendamentosDiariosTool(service);
        LocalDate seg = proximo(DayOfWeek.MONDAY);
        Agendamento criado = new Agendamento();
        criado.setId(77L);
        when(service.criarAgendamento(any()))
                .thenThrow(new ValidacaoMultiplaException(List.of("sala ocupada", "professor ausente")))
                .thenThrow(new OperacaoInvalidaException("aluno inativo"))
                .thenThrow(new IllegalStateException("banco fora"))
                .thenReturn(criado);
        when(service.avisosDePacote(77L)).thenReturn(List.of("saldo baixo"));

        Map<String, Object> r = (Map<String, Object>) tool.executar(argsSerie("10:00", seg, seg.plusDays(6)), ADMIN);

        assertThat(r).containsEntry("sucesso", true).containsEntry("totalTentativas", 5)
                .containsEntry("totalCriadas", 2).containsEntry("totalComErro", 3);
        List<Map<String, Object>> falhas = (List<Map<String, Object>>) r.get("falhas");
        assertThat((List<String>) falhas.get(0).get("motivos")).containsExactly("sala ocupada", "professor ausente");
        assertThat((List<String>) falhas.get(1).get("motivos")).containsExactly("aluno inativo");
        assertThat(((List<String>) falhas.get(2).get("motivos")).get(0)).startsWith("Erro inesperado");
        assertThat((List<String>) r.get("avisosPacote")).containsExactly("saldo baixo");
    }

    // ------------------------------------------------------------------ criar_agendamentos_recorrentes

    @Test
    void criarAgendamentosRecorrentesValidaEntradas() {
        AgendamentoService service = mock(AgendamentoService.class);
        CriarAgendamentosRecorrentesTool tool = new CriarAgendamentosRecorrentesTool(service);
        LocalDate seg = proximo(DayOfWeek.MONDAY);

        Map<String, Object> semDia = argsSerie("10:00", seg, seg.plusWeeks(2));
        assertThat((Map<String, Object>) tool.executar(semDia, ADMIN)).containsKey("erro");
        semDia.put("diaSemana", "feriado");
        assertThat((Map<String, Object>) tool.executar(semDia, ADMIN)).containsKey("erro");

        for (String fimDeSemana : List.of("sábado", "Sunday")) {
            Map<String, Object> a = argsSerie("10:00", seg, seg.plusWeeks(2));
            a.put("diaSemana", fimDeSemana);
            assertThat((Map<String, Object>) tool.executar(a, ADMIN)).containsKey("erro");
        }

        Map<String, Object> base = argsSerie("10h", seg, seg.plusWeeks(2));
        base.put("diaSemana", "segunda");
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");
        base.put("horario", "06:00");
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");
        base.put("horario", "10:00");
        base.put("dataFim", seg.minusDays(1).toString());
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");
        base.put("dataFim", seg.plusMonths(8).toString());
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");
        base.put("dataFim", seg.plusWeeks(2).toString());
        base.put("especialidadeId", 0);
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");
        base.put("especialidadeId", 4);
        base.put("alunoIds", List.of());
        assertThat((Map<String, Object>) tool.executar(base, ADMIN)).containsKey("erro");

        Map<String, Object> semOcorrencia = argsSerie("10:00", seg, seg.plusDays(1));
        semOcorrencia.put("diaSemana", "sexta-feira");
        assertThat((String) ((Map<String, Object>) tool.executar(semOcorrencia, ADMIN)).get("erro"))
                .contains("FRIDAY");
        verifyNoInteractions(service);
    }

    @Test
    void criarAgendamentosRecorrentesCriaUmaAulaPorSemana() {
        AgendamentoService service = mock(AgendamentoService.class);
        CriarAgendamentosRecorrentesTool tool = new CriarAgendamentosRecorrentesTool(service);
        LocalDate seg = proximo(DayOfWeek.MONDAY);
        Agendamento criado = new Agendamento();
        criado.setId(5L);
        when(service.criarAgendamento(any()))
                .thenReturn(criado)
                .thenThrow(new ValidacaoMultiplaException(List.of("sala ocupada")))
                .thenThrow(new OperacaoInvalidaException("professor ausente"))
                .thenThrow(new RuntimeException("timeout"));
        when(service.avisosDePacote(anyLong())).thenReturn(List.of());

        for (String nomeDia : List.of("quarta-feira", "Wednesday")) {
            Map<String, Object> a = argsSerie("15:00", seg, seg.plusWeeks(3));
            a.put("diaSemana", nomeDia);
            a.put("alunoIds", List.of(7, 8));
            Map<String, Object> r = (Map<String, Object>) tool.executar(a, ADMIN);
            assertThat(r).containsEntry("diaSemana", "WEDNESDAY").containsEntry("totalTentativas", 3);
        }
        verify(service, times(6)).criarAgendamento(any());

        for (String dia : List.of("ter", "qui", "Mon", "fri")) {
            Map<String, Object> a = argsSerie("15:00", seg, seg.plusWeeks(1));
            a.put("diaSemana", dia);
            assertThat((Map<String, Object>) tool.executar(a, ADMIN)).containsKey("totalTentativas");
        }
    }

    // ------------------------------------------------------------------ buscar_evidencias

    @Test
    void buscarEvidenciasValidaUsuarioEPedido() {
        EvidenciaService service = mock(EvidenciaService.class);
        FuncionarioRepository funcionarios = mock(FuncionarioRepository.class);
        BuscarEvidenciasTool tool = new BuscarEvidenciasTool(service, funcionarios);
        when(funcionarios.findById(1L)).thenReturn(Optional.empty());
        assertThat((Map<String, Object>) tool.executar(Map.of("tema", "lombalgia"), ADMIN))
                .containsEntry("erro", "Usuário não encontrado");

        when(funcionarios.findById(1L)).thenReturn(Optional.of(new Professor()));
        assertThat((Map<String, Object>) tool.executar(Map.of(), ADMIN)).containsKey("erro");
        assertThat((Map<String, Object>) tool.executar(Map.of("tema", "  "), ADMIN)).containsKey("erro");
        verifyNoInteractions(service);
        assertThat(tool.nome()).isEqualTo("buscar_evidencias");
        assertThat(tool.rolesPermitidas()).containsExactlyInAnyOrder(Role.ADMINISTRADOR, Role.PROFESSOR);
    }

    @Test
    void buscarEvidenciasDevolveEstudosESugestoes() {
        EvidenciaService service = mock(EvidenciaService.class);
        FuncionarioRepository funcionarios = mock(FuncionarioRepository.class);
        BuscarEvidenciasTool tool = new BuscarEvidenciasTool(service, funcionarios);
        Professor prof = new Professor();
        when(funcionarios.findById(1L)).thenReturn(Optional.of(prof));
        PesquisaEvidenciaResponseDTO resposta = new PesquisaEvidenciaResponseDTO(
                StatusPesquisaEvidencia.OK, "ok", "low back pain", 40, List.of("adulto"), "aviso", "resumo",
                List.of(new EstudoEvidenciaDTO(1, "Estudo", "Artigo", "RCT", 2020, "r", "https://pubmed/1"),
                        new EstudoEvidenciaDTO(2, "Só estudo", " ", "Revisão", 2019, "r", "https://pubmed/2")),
                List.of(new SugestaoExercicioDTO("Ponte", "Elevar o quadril", "Sem dor", 1)));
        when(service.pesquisar(any(), any())).thenReturn(resposta);

        Map<String, Object> r = (Map<String, Object>) tool.executar(
                Map.of("alunoId", 9, "complemento", "dor ao sentar"), ADMIN);

        assertThat(r).containsEntry("status", "OK").containsEntry("termosUsados", "low back pain")
                .containsEntry("resumo", "resumo");
        List<Map<String, Object>> estudos = (List<Map<String, Object>>) r.get("estudos");
        assertThat(estudos).extracting(e -> e.get("titulo")).containsExactly("Artigo", "Só estudo");
        assertThat((List<Map<String, Object>>) r.get("sugestoesExercicios")).singleElement()
                .satisfies(s -> assertThat(s).containsEntry("exercicio", "Ponte").containsEntry("estudoApoio", 1));
        ArgumentCaptor<PesquisaEvidenciaRequestDTO> pedido = ArgumentCaptor.forClass(PesquisaEvidenciaRequestDTO.class);
        verify(service).pesquisar(pedido.capture(), any());
        assertThat(pedido.getValue().alunoId()).isEqualTo(9L);
    }
}
