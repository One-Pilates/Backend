package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
import com.onePilates.agendamento.evidencia.service.EstudosEtlRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Dashboard da base de evidências (NF-02). As contagens mudam só quando o ETL carrega de novo, então a resposta
 * fica em cache por até 1 hora e é refeita antes disso se o id da última carga mudar.
 */
@Service
public class DashboardEtlService {

    static final Duration VALIDADE = Duration.ofHours(1);

    private final EstudosEtlRepository repository;
    private final Clock clock;
    private volatile Cache cache;

    @Autowired
    public DashboardEtlService(EstudosEtlRepository repository) {
        this(repository, Clock.systemUTC());
    }

    DashboardEtlService(EstudosEtlRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public DashboardEtlDTO dashboard() {
        Cache atual = cache;
        Instant agora = clock.instant();
        if (atual != null && agora.isBefore(atual.geradoEm().plus(VALIDADE))
                && Objects.equals(cargaId(atual.dados()), repository.ultimaCarga())) {
            return atual.dados();
        }
        DashboardEtlDTO dados = repository.dashboard();
        cache = new Cache(dados, agora);
        return dados;
    }

    private static Long cargaId(DashboardEtlDTO dados) {
        return dados.kpis() == null ? null : dados.kpis().cargaId();
    }

    private record Cache(DashboardEtlDTO dados, Instant geradoEm) {
    }
}
