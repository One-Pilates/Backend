package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.dashboard.dto.TendenciasDTO;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.enums.Role;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * KPIs de tendência dos dashboards Geral e Professor. O período é o mesmo dos outros cards: dos últimos
 * {@code dias} dias até o fim de hoje.
 */
@Service
public class TendenciasService {

    private final AgendamentoRepository agendamentoRepository;
    private final Clock clock;

    @Autowired
    public TendenciasService(AgendamentoRepository agendamentoRepository) {
        this(agendamentoRepository, Clock.systemDefaultZone());
    }

    TendenciasService(AgendamentoRepository agendamentoRepository, Clock clock) {
        this.agendamentoRepository = agendamentoRepository;
        this.clock = clock;
    }

    /**
     * Admin e secretaria veem todos ou filtram por professor; o professor só vê os próprios agendamentos,
     * mesmo que peça outro id.
     */
    @Transactional(readOnly = true)
    public TendenciasDTO tendencias(int dias, Long professorId, Funcionario usuario) {
        if (dias < 1 || dias > 365) {
            throw new OperacaoInvalidaException("Período deve estar entre 1 e 365 dias");
        }
        Long filtro = professorId;
        if (usuario.getRole() == Role.PROFESSOR) {
            if (professorId != null && !professorId.equals(usuario.getId())) {
                throw new AccessDeniedException("O professor só vê as próprias tendências");
            }
            filtro = usuario.getId();
        } else if (usuario.getRole() != Role.ADMINISTRADOR && usuario.getRole() != Role.SECRETARIA) {
            throw new AccessDeniedException("Sem acesso às tendências do estúdio");
        }

        LocalDate hoje = LocalDate.now(clock);
        LocalDate primeiroDia = hoje.minusDays(dias);
        LocalDateTime inicio = primeiroDia.atStartOfDay();
        LocalDateTime fim = hoje.plusDays(1).atStartOfDay();
        List<Agendamento> aulas = filtro == null
                ? agendamentoRepository.buscarAgendamentosPorIntervalo(inicio, fim)
                : agendamentoRepository.findAgendamentosByProfessorAndPeriod(filtro, inicio, fim);

        List<TendenciasDTO.FatiaEspecialidade> fatias = porEspecialidade(aulas);
        String agrupamento = agrupamento(dias);
        return new TendenciasDTO(filtro, dias, fatias.isEmpty() ? null : fatias.get(0).especialidade(), fatias,
                agrupamento, linhaDoTempo(aulas, primeiroDia, hoje, agrupamento), aulas.size());
    }

    /** Até 31 dias por dia, até 120 por semana, acima disso por mês. */
    static String agrupamento(int dias) {
        if (dias <= 31) {
            return "DIA";
        }
        return dias <= 120 ? "SEMANA" : "MES";
    }

    static LocalDate inicioDoIntervalo(LocalDate dia, String agrupamento) {
        return switch (agrupamento) {
            case "SEMANA" -> dia.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case "MES" -> dia.withDayOfMonth(1);
            default -> dia;
        };
    }

    private static LocalDate proximo(LocalDate inicio, String agrupamento) {
        return switch (agrupamento) {
            case "SEMANA" -> inicio.plusWeeks(1);
            case "MES" -> inicio.plusMonths(1);
            default -> inicio.plusDays(1);
        };
    }

    /**
     * Procura = alunos agendados: uma aula de Pilates com 4 alunos pesa 4. Aula sem aluno conta 1 para não sumir.
     * Empate fica em ordem alfabética.
     */
    static List<TendenciasDTO.FatiaEspecialidade> porEspecialidade(List<Agendamento> aulas) {
        Map<String, Long> contagem = new LinkedHashMap<>();
        for (Agendamento a : aulas) {
            String nome = a.getEspecialidade() == null ? "Sem especialidade" : a.getEspecialidade().getNome();
            int alunos = a.getAgendamentoAlunos() == null ? 0 : a.getAgendamentoAlunos().size();
            contagem.merge(nome, (long) Math.max(alunos, 1), Long::sum);
        }
        long total = contagem.values().stream().mapToLong(Long::longValue).sum();
        return contagem.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(e -> new TendenciasDTO.FatiaEspecialidade(e.getKey(), e.getValue(),
                        Math.round(e.getValue() * 1000.0 / total) / 10.0))
                .toList();
    }

    static List<TendenciasDTO.PontoLinhaDoTempo> linhaDoTempo(List<Agendamento> aulas, LocalDate primeiroDia,
                                                              LocalDate hoje, String agrupamento) {
        Map<LocalDate, Long> pontos = new TreeMap<>();
        for (LocalDate d = inicioDoIntervalo(primeiroDia, agrupamento); !d.isAfter(hoje); d = proximo(d, agrupamento)) {
            pontos.put(d, 0L);
        }
        for (Agendamento a : aulas) {
            LocalDate chave = inicioDoIntervalo(a.getDataHora().toLocalDate(), agrupamento);
            pontos.merge(chave, 1L, Long::sum);
        }
        List<TendenciasDTO.PontoLinhaDoTempo> lista = new ArrayList<>();
        pontos.forEach((d, q) -> lista.add(new TendenciasDTO.PontoLinhaDoTempo(d, q)));
        return lista;
    }
}
