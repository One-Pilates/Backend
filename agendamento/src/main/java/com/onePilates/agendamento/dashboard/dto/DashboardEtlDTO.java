package com.onePilates.agendamento.dashboard.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Dashboard da base de evidências (NF-02): KPIs da última carga do ETL, estudos por grupo e por ano. */
public record DashboardEtlDTO(Kpis kpis, List<Grupo> grupos, List<Ano> anos) {

    /**
     * @param pctResumo      artigos com resumo sobre todas as referências (inclui as não encontradas)
     * @param pctRandomizado ensaios randomizados entre os estudos com a informação preenchida
     */
    public record Kpis(long estudos, long referencias, Double pctResumo, Double pctRandomizado,
                       LocalDateTime atualizadoEm, String snapshot, Long cargaId) {
    }

    public record Grupo(String grupo, String rotulo, long estudos) {
    }

    public record Ano(int ano, long estudos) {
    }
}
