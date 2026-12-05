package com.onePilates.agendamento.notificacao.service;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.*;
import com.onePilates.agendamento.model.enums.DiaSemana;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.model.enums.TipoDestinatario;
import com.onePilates.agendamento.model.enums.TipoNotificacao;
import com.onePilates.agendamento.notificacao.dto.NotificacaoDTO;
import com.onePilates.agendamento.notificacao.repository.DispositivoPushRepository;
import com.onePilates.agendamento.notificacao.repository.NotificacaoRepository;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificacaoServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private NotificacaoRepository repo;
    private DispositivoPushRepository dispositivos;
    private FuncionarioRepository funcionarios;
    private AlunoRepository alunos;
    private ExpoPushClient push;
    private NotificacaoService service;

    private final Professor camila = Fixtures.professor(5L, "Camila");
    private final Aluno ana = Fixtures.aluno(1L, "Ana", "ana@t.com");
    private final Aluno bia = Fixtures.aluno(2L, "Bia", "bia@t.com");
    private Agendamento aula;

    @BeforeEach
    void setUp() {
        repo = mock(NotificacaoRepository.class);
        dispositivos = mock(DispositivoPushRepository.class);
        funcionarios = mock(FuncionarioRepository.class);
        alunos = mock(AlunoRepository.class);
        push = mock(ExpoPushClient.class);
        service = new NotificacaoService(repo, dispositivos, funcionarios, alunos, push, clock);
        when(repo.save(any(Notificacao.class))).thenAnswer(inv -> {
            Notificacao n = inv.getArgument(0);
            n.setId(99L);
            return n;
        });
        aula = Fixtures.aula(10L, LocalDateTime.of(2026, 12, 8, 9, 0), Fixtures.especialidade(1L, "Pilates"),
                camila, Fixtures.sala(3L, "Sala 1"));
        Fixtures.vincular(aula, ana);
        Fixtures.vincular(aula, bia);
    }

    @AfterEach
    void limpar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private List<Notificacao> salvas(int vezes) {
        ArgumentCaptor<Notificacao> c = ArgumentCaptor.forClass(Notificacao.class);
        verify(repo, times(vezes)).save(c.capture());
        return c.getAllValues();
    }

    private static Authentication auth(String email, String perfil) {
        return new UsernamePasswordAuthenticationToken(email, "x", List.of(new SimpleGrantedAuthority(perfil)));
    }

    private static Funcionario funcionario(long id, Role role, Boolean status) {
        Secretaria s = new Secretaria();
        s.setId(id);
        s.setRole(role);
        s.setStatus(status);
        return s;
    }

    @Test
    void aulaAgendadaAvisaProfessorEAlunosEEnviaPushParaQuemTemCelular() {
        when(dispositivos.findByDestinatarioTipoAndDestinatarioId(TipoDestinatario.ALUNO, 1L))
                .thenReturn(List.of(new DispositivoPush("ExponentPushToken[ana]")));

        service.aulaAgendada(aula);

        List<Notificacao> n = salvas(3);
        Notificacao prof = n.stream().filter(x -> x.getDestinatarioTipo() == TipoDestinatario.FUNCIONARIO).findFirst().orElseThrow();
        assertEquals(5L, prof.getDestinatarioId());
        assertEquals(TipoNotificacao.AULA_AGENDADA, prof.getTipo());
        assertEquals("Pilates em 08/12 às 09:00 (Sala 1), com 2 aluno(s).", prof.getMensagem());
        assertTrue(n.stream().anyMatch(x -> x.getMensagem().equals("Pilates em 08/12 às 09:00 (Sala 1) com Camila.")));
        assertEquals(LocalDateTime.of(2026, 12, 5, 12, 0), prof.getCriadaEm());
        verify(push).enviar(eq(List.of("ExponentPushToken[ana]")), eq("Aula agendada"), anyString(), anyMap());
        verify(push, times(1)).enviar(any(), any(), any(), any());
    }

    @Test
    void aulaSemProfessorEspecialidadeNemAlunos() {
        Agendamento vazia = new Agendamento();
        vazia.setId(11L);
        service.aulaAgendada(vazia);
        service.aulaCancelada(vazia, null);
        verify(repo, never()).save(any());
        assertEquals("aula", NotificacaoService.descreverAula(vazia));
    }

    @Test
    void aulaCanceladaIndicaQuemRecebeuOCreditoDeVolta() {
        service.aulaCancelada(aula, Map.of(1L, true, 2L, false));

        List<Notificacao> n = salvas(3);
        Notificacao paraAna = n.stream().filter(x -> x.getDestinatarioTipo() == TipoDestinatario.ALUNO
                && x.getDestinatarioId() == 1L).findFirst().orElseThrow();
        assertTrue(paraAna.getMensagem().endsWith("O crédito voltou para o seu pacote."));
        Notificacao paraBia = n.stream().filter(x -> x.getDestinatarioTipo() == TipoDestinatario.ALUNO
                && x.getDestinatarioId() == 2L).findFirst().orElseThrow();
        assertEquals("A aula de Pilates em 08/12 às 09:00 (Sala 1) foi cancelada.", paraBia.getMensagem());
    }

    @Test
    void alunosIncluidosERetiradosDeUmaAulaExistente() {
        service.alunosAlterados(aula, List.of(ana), List.of(bia));
        List<Notificacao> n = salvas(2);
        assertEquals(TipoNotificacao.AULA_AGENDADA, n.get(0).getTipo());
        assertEquals(TipoNotificacao.AULA_CANCELADA, n.get(1).getTipo());
        assertEquals(2L, n.get(1).getDestinatarioId());
    }

    @Test
    void lembreteDe48hTrazARegraDas24h() {
        AgendamentoAluno vinculo = aula.getAgendamentoAlunos().stream()
                .filter(v -> v.getAluno() == ana).findFirst().orElseThrow();

        service.lembreteConfirmacao(vinculo);

        Notificacao n = salvas(1).get(0);
        assertEquals(TipoNotificacao.CONFIRMAR_PRESENCA, n.getTipo());
        assertEquals(TipoDestinatario.ALUNO, n.getDestinatarioTipo());
        assertTrue(n.getMensagem().contains(NotificacaoService.REGRA_24H));
        assertEquals(10L, n.getAgendamentoId());
    }

    @Test
    void confirmacaoVaiParaSecretariaEAdministracaoAtivas() {
        when(funcionarios.findByRoleIn(NotificacaoService.GESTAO)).thenReturn(List.of(
                funcionario(20L, Role.SECRETARIA, true), funcionario(21L, Role.ADMINISTRADOR, null),
                funcionario(22L, Role.SECRETARIA, false)));

        service.alunoConfirmouPresenca(ana, aula);

        List<Notificacao> n = salvas(2);
        assertEquals(List.of(20L, 21L), n.stream().map(Notificacao::getDestinatarioId).toList());
        assertEquals("Ana confirmou presença na aula de Pilates em 08/12 às 09:00 (Sala 1) com Camila.",
                n.get(0).getMensagem());
    }

    @Test
    void cancelamentoDoAlunoAvisaGestaoEProfessorComARegraDoCredito() {
        when(funcionarios.findByRoleIn(any())).thenReturn(List.of(funcionario(20L, Role.SECRETARIA, true)));

        service.alunoCancelouPresenca(ana, aula, true);
        service.alunoCancelouPresenca(ana, aula, false);

        List<Notificacao> n = salvas(4);
        assertTrue(n.get(0).getMensagem().contains("menos de 24h: o crédito foi descontado"));
        assertEquals(5L, n.get(1).getDestinatarioId());
        assertTrue(n.get(2).getMensagem().contains("24h ou mais: o crédito não foi descontado"));
        assertEquals(TipoNotificacao.PRESENCA_CANCELADA, n.get(3).getTipo());
    }

    @Test
    void ausenciaComDatasOuDiasDaSemana() {
        when(funcionarios.findByRoleIn(any())).thenReturn(List.of(funcionario(20L, Role.SECRETARIA, true)));
        Ausencia porData = new Ausencia();
        porData.setProfessor(camila);
        porData.setDataInicio(LocalDateTime.of(2026, 12, 10, 8, 0));
        porData.setDataFim(LocalDateTime.of(2026, 12, 10, 12, 0));
        porData.setMotivo(" Médico ");
        Ausencia porDia = new Ausencia();
        porDia.setDiaSemanaInicio(DiaSemana.SEGUNDA);
        porDia.setDiaSemanaFim(DiaSemana.SEXTA);
        Ausencia mesmoDia = new Ausencia();
        mesmoDia.setDiaSemanaInicio(DiaSemana.SEGUNDA);
        mesmoDia.setDiaSemanaFim(DiaSemana.SEGUNDA);
        Ausencia soInicio = new Ausencia();
        soInicio.setDataInicio(LocalDateTime.of(2026, 12, 10, 8, 0));
        soInicio.setMotivo(" ");

        service.ausenciaProfessor(porData);
        service.ausenciaProfessor(porDia);
        service.ausenciaProfessor(mesmoDia);
        service.ausenciaProfessor(soInicio);
        service.ausenciaProfessor(new Ausencia());

        List<String> m = salvas(5).stream().map(Notificacao::getMensagem).toList();
        assertEquals("Camila informou ausência de 10/12 às 08:00 até 10/12 às 12:00. Motivo: Médico", m.get(0));
        assertEquals("Um professor informou ausência (SEGUNDA a SEXTA).", m.get(1));
        assertEquals("Um professor informou ausência (SEGUNDA).", m.get(2));
        assertEquals("Um professor informou ausência de 10/12 às 08:00.", m.get(3));
        assertEquals("Um professor informou ausência.", m.get(4));
    }

    @Test
    void pushEsperaACommitDaTransacao() {
        when(dispositivos.findByDestinatarioTipoAndDestinatarioId(any(), any()))
                .thenReturn(List.of(new DispositivoPush("ExponentPushToken[x]")));
        TransactionSynchronizationManager.initSynchronization();

        service.criar(TipoDestinatario.ALUNO, 1L, TipoNotificacao.AULA_AGENDADA, "T", "M", null);
        verify(push, never()).enviar(any(), any(), any(), any());

        for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
            s.afterCommit();
        }
        verify(push).enviar(any(), eq("T"), eq("M"), anyMap());
    }

    @Test
    void aposCommitSemTransacaoExecutaNaHora() {
        AtomicInteger c = new AtomicInteger();
        NotificacaoService.aposCommit(c::incrementAndGet);
        assertEquals(1, c.get());
    }

    @Test
    void mensagemLongaECortada() {
        String longa = "x".repeat(600);
        assertEquals(500, NotificacaoService.limitar(longa, 500).length());
        assertEquals("curta", NotificacaoService.limitar("curta", 500));
    }

    @Test
    void listarEContarDoAlunoLogado() {
        when(alunos.findByEmail("ana@t.com")).thenReturn(Optional.of(ana));
        Notificacao n = new Notificacao(TipoDestinatario.ALUNO, 1L, TipoNotificacao.AULA_AGENDADA, "T", "M", 10L,
                LocalDateTime.of(2026, 12, 5, 12, 0));
        n.setId(7L);
        when(repo.findTop50ByDestinatarioTipoAndDestinatarioIdOrderByIdDesc(TipoDestinatario.ALUNO, 1L)).thenReturn(List.of(n));
        when(repo.countByDestinatarioTipoAndDestinatarioIdAndLidaFalse(TipoDestinatario.ALUNO, 1L)).thenReturn(3L);

        List<NotificacaoDTO> lista = service.listar(auth("ana@t.com", "ALUNO"));

        assertEquals(1, lista.size());
        assertEquals(7L, lista.get(0).id());
        assertFalse(lista.get(0).lida());
        assertEquals(3L, service.contarNaoLidas(auth("ana@t.com", "ALUNO")));
    }

    @Test
    void funcionarioMarcaComoLida() {
        when(funcionarios.findByEmail("sec@t.com")).thenReturn(Optional.of(funcionario(20L, Role.SECRETARIA, true)));
        Notificacao n = new Notificacao(TipoDestinatario.FUNCIONARIO, 20L, TipoNotificacao.PRESENCA_CONFIRMADA,
                "T", "M", null, LocalDateTime.now());
        when(repo.findByIdAndDestinatarioTipoAndDestinatarioId(7L, TipoDestinatario.FUNCIONARIO, 20L)).thenReturn(Optional.of(n));
        when(repo.marcarTodasComoLidas(TipoDestinatario.FUNCIONARIO, 20L)).thenReturn(4);
        Authentication sec = auth("sec@t.com", "SECRETARIA");

        service.marcarComoLida(sec, 7L);
        service.marcarComoLida(sec, 7L);

        assertTrue(n.isLida());
        verify(repo, times(1)).save(n);
        assertEquals(4, service.marcarTodasComoLidas(sec));
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.marcarComoLida(sec, 8L));
    }

    @Test
    void usuarioDesconhecido() {
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.listar(null));
        assertThrows(EntidadeNaoEncontradaException.class,
                () -> service.listar(new UsernamePasswordAuthenticationToken(null, "x", List.of())));
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.listar(auth("x@t.com", "ALUNO")));
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.listar(auth("x@t.com", "PROFESSOR")));
    }

    @Test
    void registraTokenValidoEPassaODispositivoParaQuemLogou() {
        when(funcionarios.findByEmail("prof5@teste.com")).thenReturn(Optional.of(camila));
        DispositivoPush existente = new DispositivoPush("ExponentPushToken[abc]");
        existente.vincular(TipoDestinatario.ALUNO, 1L, LocalDateTime.MIN);
        when(dispositivos.findByToken("ExponentPushToken[abc]")).thenReturn(Optional.of(existente));

        service.registrarDispositivo(auth("prof5@teste.com", "PROFESSOR"), " ExponentPushToken[abc] ");

        assertEquals(TipoDestinatario.FUNCIONARIO, existente.getDestinatarioTipo());
        assertEquals(5L, existente.getDestinatarioId());
        assertEquals(LocalDateTime.of(2026, 12, 5, 12, 0), existente.getAtualizadoEm());
        verify(dispositivos).save(existente);
    }

    @Test
    void registraTokenNovo() {
        when(alunos.findByEmail("ana@t.com")).thenReturn(Optional.of(ana));
        when(dispositivos.findByToken(any())).thenReturn(Optional.empty());

        service.registrarDispositivo(auth("ana@t.com", "ALUNO"), "ExpoPushToken[novo]");

        ArgumentCaptor<DispositivoPush> c = ArgumentCaptor.forClass(DispositivoPush.class);
        verify(dispositivos).save(c.capture());
        assertEquals("ExpoPushToken[novo]", c.getValue().getToken());
        assertEquals(1L, c.getValue().getDestinatarioId());
    }

    @Test
    void recusaTokenInvalido() {
        Authentication a = auth("ana@t.com", "ALUNO");
        assertThrows(OperacaoInvalidaException.class, () -> service.registrarDispositivo(a, null));
        assertThrows(OperacaoInvalidaException.class, () -> service.registrarDispositivo(a, "abc"));
        assertThrows(OperacaoInvalidaException.class, () -> service.registrarDispositivo(a, "ExponentPushToken[abc"));
        assertThrows(OperacaoInvalidaException.class,
                () -> service.registrarDispositivo(a, "ExponentPushToken[" + "x".repeat(200) + "]"));
    }

    @Test
    void removeSoODispositivoDoProprioUsuario() {
        when(alunos.findByEmail("ana@t.com")).thenReturn(Optional.of(ana));
        DispositivoPush meu = new DispositivoPush("ExponentPushToken[meu]");
        meu.vincular(TipoDestinatario.ALUNO, 1L, LocalDateTime.now());
        DispositivoPush alheio = new DispositivoPush("ExponentPushToken[outro]");
        alheio.vincular(TipoDestinatario.ALUNO, 2L, LocalDateTime.now());
        DispositivoPush deFuncionario = new DispositivoPush("ExponentPushToken[func]");
        deFuncionario.vincular(TipoDestinatario.FUNCIONARIO, 1L, LocalDateTime.now());
        when(dispositivos.findByToken("ExponentPushToken[meu]")).thenReturn(Optional.of(meu));
        when(dispositivos.findByToken("ExponentPushToken[outro]")).thenReturn(Optional.of(alheio));
        when(dispositivos.findByToken("ExponentPushToken[func]")).thenReturn(Optional.of(deFuncionario));
        Authentication a = auth("ana@t.com", "ALUNO");

        service.removerDispositivo(a, "ExponentPushToken[outro]");
        service.removerDispositivo(a, "ExponentPushToken[func]");
        service.removerDispositivo(a, null);
        service.removerDispositivo(a, "ExponentPushToken[meu]");

        verify(dispositivos).delete(meu);
        verify(dispositivos, times(1)).delete(any());
        assertNull(new DispositivoPush().getId());
    }

    // ------------------------------------------------------------- ausência com aulas marcadas

    private com.onePilates.agendamento.model.ConflitoAusencia conflito(long aulaId, LocalDateTime quando) {
        Agendamento a = Fixtures.aula(aulaId, quando, Fixtures.especialidade(1L, "Pilates"), camila, Fixtures.sala(3L, "Sala 1"));
        return new com.onePilates.agendamento.model.ConflitoAusencia(a, null, quando.minusHours(48), quando.minusDays(5));
    }

    @Test
    void aulaCanceladaPorAusenciaNaoAvisaOProfessorEExplicaAoAluno() {
        service.aulaCancelada(aula, Map.of(1L, true), true);

        List<Notificacao> n = salvas(2);
        assertTrue(n.stream().allMatch(x -> x.getDestinatarioTipo() == TipoDestinatario.ALUNO));
        Notificacao paraAna = n.stream().filter(x -> x.getDestinatarioId() == 1L).findFirst().orElseThrow();
        assertEquals("A aula de Pilates em 08/12 às 09:00 (Sala 1) foi cancelada. O professor não poderá comparecer "
                + "e não houve substituto. O crédito voltou para o seu pacote.", paraAna.getMensagem());
    }

    @Test
    void conflitosDeAusenciaResumemAsAulasParaAGestao() {
        when(funcionarios.findByRoleIn(NotificacaoService.GESTAO)).thenReturn(List.of(funcionario(20L, Role.SECRETARIA, true)));
        List<com.onePilates.agendamento.model.ConflitoAusencia> pendentes = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            pendentes.add(conflito(10 + i, LocalDateTime.of(2026, 12, 8 + i, 9, 0)));
        }

        service.conflitosAusencia("Camila", pendentes, List.of(conflito(30, LocalDateTime.of(2026, 12, 5, 18, 0))));
        service.conflitosAusencia("Camila", List.of(), List.of());

        List<Notificacao> n = salvas(2);
        assertEquals(TipoNotificacao.SUBSTITUTO_NECESSARIO, n.get(0).getTipo());
        assertEquals(10L, n.get(0).getAgendamentoId());
        assertTrue(n.get(0).getMensagem().startsWith("Camila estará ausente em 6 aula(s) já marcada(s): 08/12 às 09:00 (Pilates na Sala 1); "));
        assertTrue(n.get(0).getMensagem().contains(" e mais 2."));
        assertEquals("Aulas canceladas por ausência", n.get(1).getTitulo());
        assertTrue(n.get(1).getMensagem().contains("1 aula(s) foram canceladas: 05/12 às 18:00 (Pilates na Sala 1)"));
    }

    @Test
    void lembreteECancelamentoSemSubstituto() {
        when(funcionarios.findByRoleIn(NotificacaoService.GESTAO)).thenReturn(List.of(funcionario(20L, Role.SECRETARIA, true)));
        com.onePilates.agendamento.model.ConflitoAusencia c = conflito(10, LocalDateTime.of(2026, 12, 10, 9, 0));

        service.lembreteSubstituicao(c);
        service.aulaCanceladaSemSubstituto(c);

        List<Notificacao> n = salvas(2);
        assertEquals(TipoNotificacao.LEMBRETE_SUBSTITUTO, n.get(0).getTipo());
        assertEquals("A aula de 10/12 às 09:00 (Pilates na Sala 1) continua sem professor, porque Camila estará ausente. "
                + "Se ninguém for designado até 08/12 às 09:00, ela será cancelada.", n.get(0).getMensagem());
        assertTrue(n.get(1).getMensagem().contains("ninguém substituiu Camila até o prazo"));
    }

    @Test
    void substitutoAvisaAlunosENovoProfessor() {
        aula.setProfessor(Fixtures.professor(6L, "Bruno"));
        service.professorSubstituido(aula, "Camila");

        List<Notificacao> n = salvas(3);
        Notificacao paraAluno = n.stream().filter(x -> x.getDestinatarioTipo() == TipoDestinatario.ALUNO).findFirst().orElseThrow();
        assertEquals(TipoNotificacao.PROFESSOR_SUBSTITUIDO, paraAluno.getTipo());
        assertEquals("Sua aula de Pilates em 08/12 às 09:00 (Sala 1) agora será com Bruno. Camila não poderá comparecer.",
                paraAluno.getMensagem());
        Notificacao paraBruno = n.stream().filter(x -> x.getDestinatarioTipo() == TipoDestinatario.FUNCIONARIO).findFirst().orElseThrow();
        assertEquals(6L, paraBruno.getDestinatarioId());
        assertEquals("Pilates em 08/12 às 09:00 (Sala 1), substituindo Camila, com 2 aluno(s).", paraBruno.getMensagem());

        Agendamento vazia = Fixtures.aula(11L, LocalDateTime.of(2026, 12, 9, 9, 0), null, null, null);
        service.professorSubstituido(vazia, "Camila");
        verify(repo, times(3)).save(any(Notificacao.class));
    }

    @Test
    void solicitacaoDeAulaAvisaGestaoEDepoisOAluno() {
        when(funcionarios.findByRoleIn(any())).thenReturn(List.of(funcionario(20L, Role.SECRETARIA, true),
                funcionario(21L, Role.ADMINISTRADOR, false)));
        com.onePilates.agendamento.model.SolicitacaoAgendamento s = new com.onePilates.agendamento.model.SolicitacaoAgendamento(
                ana, Fixtures.especialidade(1L, "Pilates"), camila, LocalDateTime.of(2026, 12, 8, 9, 0), null,
                LocalDateTime.of(2026, 12, 5, 12, 0));
        com.onePilates.agendamento.model.SolicitacaoAgendamento semProfessor = new com.onePilates.agendamento.model.SolicitacaoAgendamento(
                ana, Fixtures.especialidade(1L, "Pilates"), null, LocalDateTime.of(2026, 12, 8, 9, 0), null,
                LocalDateTime.of(2026, 12, 5, 12, 0));

        service.solicitacaoRecebida(s);
        service.solicitacaoRecebida(semProfessor);
        s.encerrar(com.onePilates.agendamento.model.enums.StatusSolicitacaoAgendamento.RECUSADA, "Marina", "Agenda cheia",
                LocalDateTime.of(2026, 12, 5, 13, 0));
        service.solicitacaoRecusada(s);
        service.solicitacaoRecusada(semProfessor);
        service.solicitacaoExpirada(s);

        List<Notificacao> n = salvas(5);
        assertEquals(TipoNotificacao.SOLICITACAO_AGENDAMENTO, n.get(0).getTipo());
        assertEquals(20L, n.get(0).getDestinatarioId());
        assertEquals("Ana pediu uma aula de Pilates em 08/12 às 09:00 com Camila. Confirme ou recuse na agenda.",
                n.get(0).getMensagem());
        assertEquals("Ana pediu uma aula de Pilates em 08/12 às 09:00. Confirme ou recuse na agenda.", n.get(1).getMensagem());
        assertEquals(TipoNotificacao.SOLICITACAO_RECUSADA, n.get(2).getTipo());
        assertEquals(TipoDestinatario.ALUNO, n.get(2).getDestinatarioTipo());
        assertTrue(n.get(2).getMensagem().contains("Motivo: Agenda cheia. Nenhum crédito foi usado."));
        assertTrue(n.get(3).getMensagem().endsWith("não pôde ser confirmado. Nenhum crédito foi usado."));
        assertTrue(n.get(4).getMensagem().contains("não foi confirmado a tempo"));
    }

    @Test
    void aulaPorSolicitacaoAvisaProfessorEConfirmaAoAluno() {
        service.aulaAgendadaPorSolicitacao(aula);
        List<Notificacao> n = salvas(3);
        assertTrue(n.stream().anyMatch(x -> x.getTipo() == TipoNotificacao.AULA_AGENDADA
                && x.getMensagem().equals("Pilates em 08/12 às 09:00 (Sala 1), pedida pelo aluno.")));
        assertEquals(2, n.stream().filter(x -> x.getTipo() == TipoNotificacao.SOLICITACAO_CONFIRMADA).count());

        Agendamento semProfessor = Fixtures.aula(11L, LocalDateTime.of(2026, 12, 8, 9, 0), null, null, null);
        service.aulaAgendadaPorSolicitacao(semProfessor);
        verify(repo, times(3)).save(any());
    }
}
