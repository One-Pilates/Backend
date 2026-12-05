package com.onePilates.agendamento.config;

import com.onePilates.agendamento.solicitacao.SolicitacaoAgendamentoService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.*;

class SolicitacaoAgendamentoSchedulerTest {

    @Test
    void expiraPedidosEAguentaFalha() {
        SolicitacaoAgendamentoService service = mock(SolicitacaoAgendamentoService.class);
        when(service.expirarVencidas()).thenReturn(2, 0).thenThrow(new RuntimeException("fora"));
        SolicitacaoAgendamentoScheduler scheduler = new SolicitacaoAgendamentoScheduler(service);

        scheduler.executar();
        scheduler.executar();
        scheduler.executar();

        verify(service, times(3)).expirarVencidas();
    }
}
