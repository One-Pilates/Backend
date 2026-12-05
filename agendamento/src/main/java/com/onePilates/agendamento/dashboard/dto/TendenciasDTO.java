package com.onePilates.agendamento.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * Tendências do período para os dashboards: especialidade mais procurada, divisão por especialidade e
 * linha do tempo dos agendamentos.
 *
 * @param especialidadeMaisProcurada especialidade com mais alunos agendados (null sem aulas no período)
 * @param porEspecialidade           alunos agendados por especialidade, do maior para o menor
 * @param agrupamento                DIA, SEMANA ou MES, conforme o tamanho do período
 * @param linhaDoTempo               aulas agendadas por dia, semana ou mês, incluindo os períodos sem aula
 */
public record TendenciasDTO(Long professorId, int dias, String especialidadeMaisProcurada,
                            List<FatiaEspecialidade> porEspecialidade, String agrupamento,
                            List<PontoLinhaDoTempo> linhaDoTempo, long totalAgendamentos) {

    public record FatiaEspecialidade(String especialidade, long quantidade, double percentual) {
    }

    /** {@code inicio} é o primeiro dia do intervalo (dia, segunda-feira da semana ou dia 1 do mês). */
    public record PontoLinhaDoTempo(LocalDate inicio, long quantidade) {
    }
}
