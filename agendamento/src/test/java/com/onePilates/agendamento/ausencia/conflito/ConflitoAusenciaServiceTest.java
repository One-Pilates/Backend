package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.ausencia.conflito.dto.ConflitoAusenciaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.SubstitutoDTO;
import com.onePilates.agendamento.ausencia.repository.AusenciaRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.HistoricoAula;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ConflitoAusenciaServiceTest {

    // sábado, 05/12/2026 ao meio-dia em São Paulo
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 5, 12, 0);

    private ConflitoAusenciaRepository conflitos;
    private HistoricoAulaRepository historicos;
    private AgendamentoRepository agendamentos;
    private AusenciaRepository ausencias;
    private ProfessorRepository professores;
    private AgendamentoService agendamentoService;
    private RegistroConflitos registro;
    private NotificacaoService notificacoes;
    private ConflitoAusenciaService service;

    private final Especialidade pilates = Fixtures.especialidade(1L, "Pilates");
    private final Sala sala = Fixtures.sala(3L, "Sala 1");
    private final Professor camila = Fixtures.professor(5L, "Camila");

    @BeforeEach
    void setUp() {
        conflitos = mock(ConflitoAusenciaRepository.class);
        historicos = mock(HistoricoAulaRepository.class);
        agendamentos = mock(AgendamentoRepository.class);
        ausencias = mock(AusenciaRepository.class);
        professores = mock(ProfessorRepository.class);
        agendamentoService = mock(AgendamentoService.class);
        registro = mock(RegistroConflitos.class);
        notificacoes = mock(NotificacaoService.class);
        service = new ConflitoAusenciaService(conflitos, historicos, agendamentos, ausencias, professores,
                agendamentoService, registro, notificacoes, clock);
        when(conflitos.save(any(ConflitoAusencia.class))).thenAnswer(inv -> inv.getArgument(0));
        when(registro.autorAtual()).thenReturn("Sec");
    }

    private Agendamento aula(long id, LocalDateTime quando) {
        return Fixtures.aula(id, quando, pilates, camila, sala);
    }

    private Ausencia ausencia(LocalDateTime inicio, LocalDateTime fim) {
        Ausencia a = new Ausencia();
        a.setId(7);
        a.setProfessor(camila);
        a.setDataInicio(inicio);
        a.setDataFim(fim);
        return a;
    }

    private ConflitoAusencia conflito(long id, Agendamento aula, LocalDateTime prazo) {
        ConflitoAusencia c = new ConflitoAusencia(aula, ausencia(null, null), prazo, agora.minusDays(3));
        c.setId(id);
        return c;
    }

    @Test
    void prazoNormalCurtoOuCancelamentoNaHora() {
        assertThat(service.calcularPrazo(agora.plusDays(5), agora)).isEqualTo(agora.plusDays(5).minusHours(48));
        assertThat(service.calcularPrazo(agora.plusHours(30), agora)).isEqualTo(agora.plusHours(18));
        assertThat(service.calcularPrazo(agora.plusHours(10), agora)).isNull();
        service.prazoCurtoHoras = 0;
        assertThat(service.calcularPrazo(agora.plusHours(30), agora)).isNull();
    }

    @Test
    void detectarCriaAlertasCancelaOQueNaoTemTempoEAvisaAGestao() {
        Agendamento longe = aula(1, LocalDateTime.of(2026, 12, 10, 9, 0));
        Agendamento perto = aula(2, LocalDateTime.of(2026, 12, 5, 18, 0));
        Agendamento jaComAlerta = aula(3, LocalDateTime.of(2026, 12, 9, 9, 0));
        Agendamento passada = aula(4, LocalDateTime.of(2026, 12, 4, 9, 0));
        Agendamento foraDoPeriodo = aula(5, LocalDateTime.of(2026, 12, 20, 9, 0));
        when(agendamentos.findByProfessorId(5L)).thenReturn(List.of(longe, perto, jaComAlerta, passada, foraDoPeriodo));
        when(registro.pendente(3L)).thenReturn(Optional.of(conflito(30, jaComAlerta, agora)));
        Ausencia a = ausencia(LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2026, 12, 12, 23, 59));

        assertThat(service.detectar(a)).isEqualTo(2);

        verify(agendamentoService).excluirAgendamento(eq(2L), contains("menos de 12h"));
        verify(registro).registrar(eq(1L), eq(AcaoHistoricoAula.CONFLITO_AUSENCIA), contains("08/12 às 09:00"));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ConflitoAusencia>> pend = ArgumentCaptor.forClass(List.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ConflitoAusencia>> canc = ArgumentCaptor.forClass(List.class);
        verify(notificacoes).conflitosAusencia(eq("Camila"), pend.capture(), canc.capture());
        assertThat(pend.getValue()).extracting(ConflitoAusencia::getAgendamentoId).containsExactly(1L);
        assertThat(pend.getValue().get(0).getPrazo()).isEqualTo(LocalDateTime.of(2026, 12, 8, 9, 0));
        assertThat(pend.getValue().get(0).getDescricaoAula()).isEqualTo("Pilates na Sala 1");
        assertThat(canc.getValue()).extracting(ConflitoAusencia::getAgendamentoId).containsExactly(2L);
    }

    @Test
    void detectarSemProfessorNaoFazNada() {
        assertThat(service.detectar(null)).isZero();
        assertThat(service.detectar(new Ausencia())).isZero();
        verifyNoInteractions(notificacoes);
    }

    @Test
    void ausenciaAlteradaResolveOQueSaiuDoPeriodoEDetectaDeNovo() {
        Agendamento dentro = aula(1, LocalDateTime.of(2026, 12, 10, 9, 0));
        Agendamento fora = aula(2, LocalDateTime.of(2026, 12, 15, 9, 0));
        ConflitoAusencia cDentro = conflito(10, dentro, agora.plusDays(3));
        ConflitoAusencia cFora = conflito(11, fora, agora.plusDays(8));
        ConflitoAusencia cSemAula = conflito(12, aula(9, agora.plusDays(4)), agora.plusDays(2));
        when(conflitos.findByAusenciaIdAndStatus(7, StatusConflitoAusencia.PENDENTE)).thenReturn(List.of(cDentro, cFora, cSemAula));
        when(agendamentos.findById(1L)).thenReturn(Optional.of(dentro));
        when(agendamentos.findById(2L)).thenReturn(Optional.of(fora));
        when(agendamentos.findById(9L)).thenReturn(Optional.empty());
        when(agendamentos.findByProfessorId(5L)).thenReturn(List.of());

        service.ausenciaAlterada(ausencia(LocalDateTime.of(2026, 12, 7, 0, 0), LocalDateTime.of(2026, 12, 11, 23, 0)));

        assertThat(cDentro.getStatus()).isEqualTo(StatusConflitoAusencia.PENDENTE);
        assertThat(cFora.getStatus()).isEqualTo(StatusConflitoAusencia.RESOLVIDO);
        assertThat(cFora.getResolvidoPor()).isEqualTo("Sec");
        assertThat(cSemAula.getStatus()).isEqualTo(StatusConflitoAusencia.RESOLVIDO);
        verify(registro).registrar(eq(2L), eq(AcaoHistoricoAula.CONFLITO_RESOLVIDO), contains("fora do período"));
    }

    @Test
    void ausenciaRemovidaDevolveAAulaAoProfessor() {
        ConflitoAusencia c = conflito(10, aula(1, agora.plusDays(5)), agora.plusDays(3));
        when(conflitos.findByAusenciaIdAndStatus(7, StatusConflitoAusencia.PENDENTE)).thenReturn(List.of(c));

        assertThat(service.temPendentes(7)).isTrue();
        service.ausenciaRemovida(7);

        assertThat(c.getStatus()).isEqualTo(StatusConflitoAusencia.RESOLVIDO);
        assertThat(c.getDesfecho()).contains("Camila continua na aula");
        when(conflitos.findByAusenciaIdAndStatus(8, StatusConflitoAusencia.PENDENTE)).thenReturn(List.of());
        assertThat(service.temPendentes(8)).isFalse();
    }

    @Test
    void substitutosSaoOsLivresQueAtendemAEspecialidade() {
        Agendamento a = aula(1, LocalDateTime.of(2026, 12, 10, 9, 0));
        ConflitoAusencia c = conflito(10, a, agora.plusDays(3));
        when(conflitos.findById(10L)).thenReturn(Optional.of(c));
        when(agendamentos.findById(1L)).thenReturn(Optional.of(a));
        Professor livre = prof(6, "bruno", true, pilates);
        Professor ocupado = prof(7, "Carla", true, pilates);
        Professor ausente = prof(8, "Davi", true, pilates);
        Professor inativo = prof(9, "Eva", false, pilates);
        Professor outraEsp = prof(11, "Fabio", true, Fixtures.especialidade(2L, "RPG"));
        Professor semStatus = prof(12, "Alice", null, pilates);
        camila.setEspecialidades(Set.of(pilates));
        when(professores.findAll()).thenReturn(List.of(camila, livre, ocupado, ausente, inativo, outraEsp, semStatus));
        when(agendamentos.existsByProfessorIdAndDataHoraExcludingId(eq(7L), any(), eq(1L))).thenReturn(true);
        Ausencia ausenciaDavi = ausencia(a.getDataHora().minusHours(1), a.getDataHora().plusHours(1));
        when(ausencias.findByProfessorId(8L)).thenReturn(List.of(ausenciaDavi));

        List<SubstitutoDTO> s = service.substitutos(10L);

        assertThat(s).extracting(SubstitutoDTO::nome).containsExactly("Alice", "bruno");
    }

    private static Professor prof(long id, String nome, Boolean status, Especialidade esp) {
        Professor p = Fixtures.professor(id, nome);
        p.setStatus(status);
        p.setEspecialidades(Set.of(esp));
        return p;
    }

    @Test
    void substituirPassaPelaEdicaoDaAula() {
        Agendamento a = aula(1, agora.plusDays(5));
        ConflitoAusencia c = conflito(10, a, agora.plusDays(3));
        when(conflitos.findById(10L)).thenReturn(Optional.of(c));

        ConflitoAusenciaDTO dto = service.substituir(10L, 6L);

        ArgumentCaptor<AgendamentoDTO> enviado = ArgumentCaptor.forClass(AgendamentoDTO.class);
        verify(agendamentoService).atualizarAgendamento(eq(1L), enviado.capture());
        assertThat(enviado.getValue().getProfessorId()).isEqualTo(6L);
        assertThat(dto.id()).isEqualTo(10L);
        assertThatThrownBy(() -> service.substituir(10L, 5L)).isInstanceOf(OperacaoInvalidaException.class);
        assertThatThrownBy(() -> service.substituir(10L, null)).isInstanceOf(OperacaoInvalidaException.class);
    }

    @Test
    void alertaResolvidoOuInexistenteNaoAceitaAcao() {
        ConflitoAusencia c = conflito(10, aula(1, agora.plusDays(5)), agora.plusDays(3));
        c.encerrar(StatusConflitoAusencia.SUBSTITUIDO, "Sec", "ok", agora);
        when(conflitos.findById(10L)).thenReturn(Optional.of(c));
        when(conflitos.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.substituir(10L, 6L)).isInstanceOf(OperacaoInvalidaException.class);
        assertThatThrownBy(() -> service.cancelar(99L, null)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void cancelarPelaEquipeGuardaOMotivo() {
        Agendamento a = aula(1, agora.plusDays(5));
        when(conflitos.findById(10L)).thenReturn(Optional.of(conflito(10, a, agora.plusDays(3))));
        when(agendamentos.findById(1L)).thenReturn(Optional.of(a));

        service.cancelar(10L, "  sem professor de Pilates  ");
        verify(agendamentoService).excluirAgendamento(1L,
                "Cancelada pela equipe porque Camila estará ausente. Motivo: sem professor de Pilates");

        service.cancelar(10L, " ");
        verify(agendamentoService).excluirAgendamento(1L, "Cancelada pela equipe porque Camila estará ausente.");

        when(agendamentos.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.cancelar(10L, null)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void listaPendentesEHistorico() {
        Agendamento a = aula(1, agora.plusDays(5));
        when(conflitos.findByStatusOrderByPrazoAsc(StatusConflitoAusencia.PENDENTE)).thenReturn(List.of(conflito(10, a, agora)));
        when(historicos.findByAgendamentoIdOrderByIdAsc(1L)).thenReturn(List.of(
                new HistoricoAula(1L, AcaoHistoricoAula.PROFESSOR_TROCADO, "Sec", "Troca", agora)));

        assertThat(service.pendentes()).extracting(ConflitoAusenciaDTO::professorAusente).containsExactly("Camila");
        assertThat(service.historico(1L)).singleElement().satisfies(h -> {
            assertThat(h.autor()).isEqualTo("Sec");
            assertThat(h.acao()).isEqualTo(AcaoHistoricoAula.PROFESSOR_TROCADO);
        });
    }

    @Test
    void rotinaCancelaOsVencidosEAvisaAGestao() {
        Agendamento a = aula(1, agora.plusHours(40));
        ConflitoAusencia vencido = conflito(10, a, agora.minusMinutes(5));
        when(conflitos.findByStatusAndPrazoLessThanEqual(StatusConflitoAusencia.PENDENTE, agora)).thenReturn(List.of(vencido));
        when(conflitos.findById(10L)).thenReturn(Optional.of(vencido));
        when(agendamentos.existsById(1L)).thenReturn(true);

        assertThat(service.vencidos()).containsExactly(10L);
        assertThat(service.cancelarVencido(10L)).isTrue();

        verify(agendamentoService).excluirAgendamento(eq(1L), contains("ninguém substituiu Camila"));
        verify(notificacoes).aulaCanceladaSemSubstituto(vencido);
    }

    @Test
    void rotinaIgnoraJaResolvidoEEncerraQuandoAAulaSumiu() {
        ConflitoAusencia semAula = conflito(10, aula(1, agora.plusHours(40)), agora.minusMinutes(5));
        ConflitoAusencia resolvido = conflito(11, aula(2, agora.plusHours(40)), agora.minusMinutes(5));
        resolvido.encerrar(StatusConflitoAusencia.SUBSTITUIDO, "Sec", "ok", agora);
        when(conflitos.findById(10L)).thenReturn(Optional.of(semAula));
        when(conflitos.findById(11L)).thenReturn(Optional.of(resolvido));
        when(conflitos.findById(12L)).thenReturn(Optional.empty());

        assertThat(service.cancelarVencido(10L)).isFalse();
        assertThat(semAula.getStatus()).isEqualTo(StatusConflitoAusencia.CANCELADA);
        assertThat(semAula.getResolvidoPor()).isEqualTo(RegistroConflitos.SISTEMA);
        assertThat(service.cancelarVencido(11L)).isFalse();
        assertThat(service.cancelarVencido(12L)).isFalse();
        verifyNoInteractions(agendamentoService);
    }

    @Test
    void lembreteSoQuandoOAlertaNasceuAntesDaJanela() {
        ConflitoAusencia antigo = conflito(10, aula(1, agora.plusHours(60)), agora.plusHours(12));
        ConflitoAusencia recente = conflito(11, aula(2, agora.plusHours(30)), agora.plusHours(18));
        recente.setCriadoEm(agora.minusHours(1));
        ConflitoAusencia vencido = conflito(12, aula(3, agora.plusHours(10)), agora.minusHours(1));
        when(conflitos.findByStatusAndLembreteEnviadoEmIsNullAndPrazoLessThanEqual(StatusConflitoAusencia.PENDENTE,
                agora.plusHours(24))).thenReturn(List.of(antigo, recente, vencido));

        assertThat(service.enviarLembretes()).isEqualTo(1);

        verify(notificacoes).lembreteSubstituicao(antigo);
        verify(notificacoes, never()).lembreteSubstituicao(recente);
        assertThat(List.of(antigo, recente, vencido)).allSatisfy(c -> assertThat(c.getLembreteEnviadoEm()).isEqualTo(agora));
    }
}
