package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.ConflitoAusencia;
import com.onePilates.agendamento.model.HistoricoAula;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.AcaoHistoricoAula;
import com.onePilates.agendamento.model.enums.StatusConflitoAusencia;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RegistroConflitosTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDateTime agora = LocalDateTime.of(2026, 12, 5, 12, 0);
    private ConflitoAusenciaRepository conflitos;
    private HistoricoAulaRepository historicos;
    private FuncionarioRepository funcionarios;
    private NotificacaoService notificacoes;
    private RegistroConflitos registro;

    private final Professor camila = Fixtures.professor(5L, "Camila");
    private final Professor bruno = Fixtures.professor(6L, "Bruno");
    private Agendamento aula;

    @BeforeEach
    void setUp() {
        conflitos = mock(ConflitoAusenciaRepository.class);
        historicos = mock(HistoricoAulaRepository.class);
        funcionarios = mock(FuncionarioRepository.class);
        notificacoes = mock(NotificacaoService.class);
        registro = new RegistroConflitos(conflitos, historicos, funcionarios, notificacoes, clock);
        aula = Fixtures.aula(1L, agora.plusDays(5), Fixtures.especialidade(1L, "Pilates"), bruno, Fixtures.sala(3L, "Sala 1"));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "sec@t.com", "x", List.of(new SimpleGrantedAuthority("SECRETARIA"))));
        when(funcionarios.findByEmail("sec@t.com")).thenReturn(Optional.of(Fixtures.professor(20L, "Sec")));
    }

    @AfterEach
    void limpar() {
        SecurityContextHolder.clearContext();
    }

    private ConflitoAusencia conflito() {
        Agendamento original = Fixtures.aula(1L, aula.getDataHora(), aula.getEspecialidade(), camila, aula.getSala());
        return new ConflitoAusencia(original, null, agora.plusDays(3), agora);
    }

    private List<HistoricoAula> historico(int vezes) {
        ArgumentCaptor<HistoricoAula> c = ArgumentCaptor.forClass(HistoricoAula.class);
        verify(historicos, times(vezes)).save(c.capture());
        return c.getAllValues();
    }

    @Test
    void pendenteDaAula() {
        assertThat(registro.pendente(null)).isEmpty();
        ConflitoAusencia c = conflito();
        when(conflitos.findFirstByAgendamentoIdAndStatus(1L, StatusConflitoAusencia.PENDENTE)).thenReturn(Optional.of(c));
        assertThat(registro.pendente(1L)).contains(c);
    }

    @Test
    void trocaDeProfessorNumaAulaComAlertaViraSubstituicao() {
        ConflitoAusencia c = conflito();

        registro.aulaAtualizada(aula, camila, true, Optional.of(c));

        assertThat(c.getStatus()).isEqualTo(StatusConflitoAusencia.SUBSTITUIDO);
        assertThat(c.getResolvidoPor()).isEqualTo("Sec");
        assertThat(c.getDesfecho()).isEqualTo("Substituído por Bruno");
        verify(notificacoes).professorSubstituido(aula, "Camila");
        HistoricoAula h = historico(1).get(0);
        assertThat(h.getAcao()).isEqualTo(AcaoHistoricoAula.PROFESSOR_TROCADO);
        assertThat(h.getDetalhe()).isEqualTo("Professor trocado de Camila para Bruno, porque Camila estará ausente.");
        assertThat(h.getAutor()).isEqualTo("Sec");
    }

    @Test
    void edicaoSemTrocaResolveOAlertaETrocaSemAlertaSoVaiParaOHistorico() {
        ConflitoAusencia c = conflito();
        registro.aulaAtualizada(aula, bruno, false, Optional.of(c));
        assertThat(c.getStatus()).isEqualTo(StatusConflitoAusencia.RESOLVIDO);

        registro.aulaAtualizada(aula, camila, true, Optional.empty());
        registro.aulaAtualizada(aula, bruno, false, Optional.empty());

        List<HistoricoAula> h = historico(2);
        assertThat(h.get(0).getAcao()).isEqualTo(AcaoHistoricoAula.CONFLITO_RESOLVIDO);
        assertThat(h.get(1).getDetalhe()).isEqualTo("Professor trocado de Camila para Bruno.");
        verify(notificacoes, never()).professorSubstituido(any(), any());
    }

    @Test
    void exclusaoEncerraOAlertaComOMotivo() {
        ConflitoAusencia c = conflito();
        registro.aulaExcluida(aula, Optional.of(c), "Cancelada automaticamente");
        registro.aulaExcluida(aula, Optional.empty(), null);

        assertThat(c.getStatus()).isEqualTo(StatusConflitoAusencia.CANCELADA);
        assertThat(c.getDesfecho()).isEqualTo("Cancelada automaticamente");
        List<HistoricoAula> h = historico(2);
        assertThat(h.get(1).getDetalhe()).isEqualTo("Aula excluída pela equipe.");
    }

    @Test
    void semLoginOAutorEOSistema() {
        SecurityContextHolder.clearContext();
        assertThat(registro.autorAtual()).isEqualTo(RegistroConflitos.SISTEMA);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("x@t.com", "x", List.of()));
        assertThat(registro.autorAtual()).isEqualTo(RegistroConflitos.SISTEMA);

        registro.registrar(1L, AcaoHistoricoAula.CONFLITO_AUSENCIA, "Camila estará ausente.");
        assertThat(historico(1).get(0).getAutor()).isEqualTo(RegistroConflitos.SISTEMA);
    }

    @Test
    void modelosCortamTextoLongo() {
        HistoricoAula h = new HistoricoAula(1L, AcaoHistoricoAula.CANCELADA, "a".repeat(200), "d".repeat(600), agora);
        assertThat(h.getAutor()).hasSize(120);
        assertThat(h.getDetalhe()).hasSize(500);
        assertThat(new HistoricoAula(1L, AcaoHistoricoAula.CANCELADA, " ", "x", agora).getAutor()).isEqualTo("Sistema");

        ConflitoAusencia c = conflito();
        c.encerrar(StatusConflitoAusencia.CANCELADA, "Sec", "m".repeat(400), agora);
        assertThat(c.getDesfecho()).hasSize(300);
        assertThat(c.getResolvidoEm()).isEqualTo(agora);
        assertThat(new ConflitoAusencia(Fixtures.aula(2L, agora, null, camila, null), null, agora, agora).getDescricaoAula())
                .isEqualTo("Aula");
    }
}
