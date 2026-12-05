package com.onePilates.agendamento.config;

import com.onePilates.agendamento.solicitacao.SolicitacaoAgendamentoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Encerra os pedidos de aula cujo horário chegou sem resposta da secretaria e avisa o aluno.
 * Para desligar: {@code app.solicitacao.rotina-ativa=false}.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.solicitacao.rotina-ativa", havingValue = "true", matchIfMissing = true)
public class SolicitacaoAgendamentoScheduler {

    private static final Logger logger = LoggerFactory.getLogger(SolicitacaoAgendamentoScheduler.class);

    private final SolicitacaoAgendamentoService service;

    public SolicitacaoAgendamentoScheduler(SolicitacaoAgendamentoService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${app.solicitacao.intervalo-ms:300000}",
            initialDelayString = "${app.solicitacao.atraso-inicial-ms:120000}")
    public void executar() {
        try {
            int expiradas = service.expirarVencidas();
            if (expiradas > 0) {
                logger.info("{} pedido(s) de aula expiraram sem resposta", expiradas);
            }
        } catch (Exception e) {
            logger.error("Falha ao expirar pedidos de aula", e);
        }
    }
}
