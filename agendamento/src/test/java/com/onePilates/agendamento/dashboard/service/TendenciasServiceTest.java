package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.dashboard.dto.TendenciasDTO;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Administrador;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Especialidade mais procurada, pizza por especialidade e linha do tempo, com o acesso de cada perfil. */
class TendenciasServiceTest {

    // sábado, 05/12/2026 ao meio-dia em São Paulo
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final LocalDate hoje = LocalDate.of(2026, 12, 5);
    private final Especialidade pilates = Fixtures.especialidade(1L, "Pilates");
    private final Especialidade rpg = Fixtures.especialidade(2L, "RPG");
    private final Professor camila = Fixtures.professor(5L, "Camila");

    private Agendamento aula(long id, LocalDate dia, Especialidade e, int alunos) {
        Agendamento a = Fixtures.aula(id, dia.atTime(9, 0), e, camila, Fixtures.sala(1L, "Sala"));
        for (int i = 0; i < alunos; i++) {
            Fixtures.vincular(a, Fixtures.aluno(id * 10 + i, "Aluno " + i, "a" + id + i + "@t.com"));
        }
        return a;
    }

    private static Funcionario admin() {
        Administrador a = new Administrador();
        a.setId(1L);
        a.setRole(Role.ADMINISTRADOR);
        return a;
    }

    @Test
    void geralSomaAlunosPorEspecialidadeEMontaALinhaDoTempoDiaria() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        when(repo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(
                aula(1, hoje, pilates, 3), aula(2, hoje.minusDays(1), rpg, 1),
                aula(3, hoje.minusDays(1), rpg, 0), aula(4, hoje.minusDays(6), pilates, 2)));
        TendenciasService s = new TendenciasService(repo, clock);

        TendenciasDTO t = s.tendencias(7, null, admin());

        verify(repo).buscarAgendamentosPorIntervalo(LocalDateTime.of(2026, 11, 28, 0, 0), LocalDateTime.of(2026, 12, 6, 0, 0));
        assertEquals("Pilates", t.especialidadeMaisProcurada());
        assertEquals(List.of(new TendenciasDTO.FatiaEspecialidade("Pilates", 5, 71.4),
                new TendenciasDTO.FatiaEspecialidade("RPG", 2, 28.6)), t.porEspecialidade());
        assertEquals("DIA", t.agrupamento());
        assertEquals(8, t.linhaDoTempo().size());
        assertEquals(new TendenciasDTO.PontoLinhaDoTempo(hoje.minusDays(1), 2), t.linhaDoTempo().get(6));
        assertEquals(new TendenciasDTO.PontoLinhaDoTempo(hoje, 1), t.linhaDoTempo().get(7));
        assertEquals(4, t.totalAgendamentos());
        assertNull(t.professorId());
    }

    @Test
    void adminFiltraPorProfessorESemAulasNaoTemEspecialidade() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        when(repo.findAgendamentosByProfessorAndPeriod(eq(5L), any(), any())).thenReturn(List.of());
        TendenciasService s = new TendenciasService(repo, clock);

        TendenciasDTO t = s.tendencias(90, 5L, admin());

        assertEquals(5L, t.professorId());
        assertNull(t.especialidadeMaisProcurada());
        assertEquals("SEMANA", t.agrupamento());
        assertEquals(LocalDate.of(2026, 8, 31), t.linhaDoTempo().get(0).inicio());
        assertEquals(0, t.linhaDoTempo().stream().mapToLong(TendenciasDTO.PontoLinhaDoTempo::quantidade).sum());
        verify(repo, never()).buscarAgendamentosPorIntervalo(any(), any());
    }

    @Test
    void professorSempreVeOsProprios() {
        AgendamentoRepository repo = mock(AgendamentoRepository.class);
        when(repo.findAgendamentosByProfessorAndPeriod(eq(5L), any(), any()))
                .thenReturn(List.of(aula(1, hoje.minusDays(40), pilates, 1)));
        TendenciasService s = new TendenciasService(repo, clock);

        TendenciasDTO t = s.tendencias(180, null, camila);

        assertEquals(5L, t.professorId());
        assertEquals("MES", t.agrupamento());
        assertEquals(LocalDate.of(2026, 6, 1), t.linhaDoTempo().get(0).inicio());
        assertEquals(new TendenciasDTO.PontoLinhaDoTempo(LocalDate.of(2026, 10, 1), 1), t.linhaDoTempo().get(4));
        assertThrows(AccessDeniedException.class, () -> s.tendencias(30, 6L, camila));
    }

    @Test
    void validaPeriodoEPerfil() {
        TendenciasService s = new TendenciasService(mock(AgendamentoRepository.class), clock);
        assertThrows(OperacaoInvalidaException.class, () -> s.tendencias(0, null, admin()));
        assertThrows(OperacaoInvalidaException.class, () -> s.tendencias(366, null, admin()));

        Professor semPerfil = Fixtures.professor(9L, "X");
        semPerfil.setRole(Role.ALUNO);
        assertThrows(AccessDeniedException.class, () -> s.tendencias(30, null, semPerfil));
    }

    @Test
    void aulaSemEspecialidadeEDesempateAlfabetico() {
        Agendamento semEsp = aula(1, hoje, pilates, 1);
        semEsp.setEspecialidade(null);
        List<TendenciasDTO.FatiaEspecialidade> f = TendenciasService.porEspecialidade(
                List.of(aula(2, hoje, rpg, 1), semEsp, aula(3, hoje, pilates, 1)));
        assertEquals(List.of("Pilates", "RPG", "Sem especialidade"),
                f.stream().map(TendenciasDTO.FatiaEspecialidade::especialidade).toList());
    }
}
