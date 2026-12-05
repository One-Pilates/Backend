package com.onePilates.agendamento.dashboard.service;

import com.onePilates.agendamento.dashboard.dto.DashboardEtlDTO;
import com.onePilates.agendamento.evidencia.service.EstudosEtlRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Cache de 1 hora do dashboard da base de evidências, invalidado quando a carga do ETL muda. */
class DashboardEtlServiceTest {

    private final AtomicReference<Instant> agora = new AtomicReference<>(Instant.parse("2026-12-05T10:00:00Z"));
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora.get();
        }
    };

    private static DashboardEtlDTO dados(Long cargaId) {
        return new DashboardEtlDTO(new DashboardEtlDTO.Kpis(10, 20, 90.0, 80.0, null, null, cargaId),
                List.of(), List.of());
    }

    @Test
    void reaproveitaDentroDaHoraEnquantoACargaNaoMuda() {
        EstudosEtlRepository repo = mock(EstudosEtlRepository.class);
        DashboardEtlDTO primeira = dados(1L);
        when(repo.dashboard()).thenReturn(primeira);
        when(repo.ultimaCarga()).thenReturn(1L);
        DashboardEtlService service = new DashboardEtlService(repo, clock);

        assertSame(primeira, service.dashboard());
        agora.set(agora.get().plusSeconds(1800));
        assertSame(primeira, service.dashboard());

        verify(repo, times(1)).dashboard();
    }

    @Test
    void refazQuandoACargaMudaOuAHoraPassa() {
        EstudosEtlRepository repo = mock(EstudosEtlRepository.class);
        DashboardEtlDTO d1 = dados(1L);
        DashboardEtlDTO d2 = dados(2L);
        DashboardEtlDTO d3 = dados(2L);
        when(repo.dashboard()).thenReturn(d1, d2, d3);
        when(repo.ultimaCarga()).thenReturn(2L);
        DashboardEtlService service = new DashboardEtlService(repo, clock);

        assertSame(d1, service.dashboard());
        assertSame(d2, service.dashboard());
        agora.set(agora.get().plusSeconds(3601));
        assertSame(d3, service.dashboard());
    }

    @Test
    void baseSemKpisTambemEntraNoCache() {
        EstudosEtlRepository repo = mock(EstudosEtlRepository.class);
        DashboardEtlDTO vazio = new DashboardEtlDTO(null, List.of(), List.of());
        when(repo.dashboard()).thenReturn(vazio);
        when(repo.ultimaCarga()).thenReturn(null);
        DashboardEtlService service = new DashboardEtlService(repo);

        assertSame(vazio, service.dashboard());
        assertSame(vazio, service.dashboard());
        verify(repo, times(1)).dashboard();
    }
}
