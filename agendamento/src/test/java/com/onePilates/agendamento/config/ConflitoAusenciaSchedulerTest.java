package com.onePilates.agendamento.config;

import com.onePilates.agendamento.ausencia.conflito.ConflitoAusenciaService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.Mockito.*;

class ConflitoAusenciaSchedulerTest {

    @Test
    void lembraECancelaCadaVencidoMesmoSeUmFalhar() {
        ConflitoAusenciaService service = mock(ConflitoAusenciaService.class);
        when(service.enviarLembretes()).thenThrow(new RuntimeException("fora"));
        when(service.vencidos()).thenReturn(List.of(1L, 2L));
        when(service.cancelarVencido(1L)).thenThrow(new RuntimeException("falhou"));

        new ConflitoAusenciaScheduler(service).executar();

        verify(service).cancelarVencido(1L);
        verify(service).cancelarVencido(2L);
    }
}
