package com.onePilates.agendamento.pacote.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.pacote.dto.CreditoEspecialidadeDTO;
import com.onePilates.agendamento.pacote.dto.PacoteResponseDTO;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Créditos por especialidade: saldo do pacote mais o uso em aulas passadas e futuras. */
class CreditoAulaServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T12:00:00Z"), ZoneId.of("America/Sao_Paulo"));

    private CreditoAulaService service(List<PacoteResponseDTO> saldos, List<Object[]> uso) {
        PacoteAulaService pacotes = mock(PacoteAulaService.class);
        AgendamentoAlunoRepository repo = mock(AgendamentoAlunoRepository.class);
        when(pacotes.listar(3L)).thenReturn(saldos);
        when(repo.contarCreditosDebitados(eq(3L), eq(LocalDateTime.now(clock)))).thenReturn(uso);
        return new CreditoAulaService(pacotes, repo, clock);
    }

    private static List<Object[]> uso(Object[]... linhas) {
        return new ArrayList<>(List.of(linhas));
    }

    @Test
    void juntaSaldoComUsoPassadoEFuturo() {
        CreditoAulaService s = service(
                List.of(new PacoteResponseDTO(10L, "Pilates", 4), new PacoteResponseDTO(11L, "RPG", 0),
                        new PacoteResponseDTO(12L, "Shiatsu", 0)),
                uso(new Object[]{10L, 8L, 6L}, new Object[]{11L, 2L, null}));

        List<CreditoEspecialidadeDTO> r = s.resumo(3L, false);

        assertEquals(3, r.size());
        assertEquals(new CreditoEspecialidadeDTO(10L, "Pilates", 4, 6, 2), r.get(0));
        assertEquals(new CreditoEspecialidadeDTO(11L, "RPG", 0, 0, 2), r.get(1));
        assertEquals(new CreditoEspecialidadeDTO(12L, "Shiatsu", 0, 0, 0), r.get(2));
    }

    @Test
    void alunoVeSoAsEspecialidadesComSaldoOuUso() {
        CreditoAulaService s = service(
                List.of(new PacoteResponseDTO(10L, "Pilates", 0), new PacoteResponseDTO(11L, "RPG", -1),
                        new PacoteResponseDTO(12L, "Shiatsu", 0), new PacoteResponseDTO(13L, "Yoga", 0)),
                uso(new Object[]{10L, 3L, 3L}, new Object[]{13L, 1L, 0L}));

        List<CreditoEspecialidadeDTO> r = s.resumo(3L, true);

        assertEquals(List.of("Pilates", "RPG", "Yoga"), r.stream().map(CreditoEspecialidadeDTO::especialidade).toList());
    }
}
