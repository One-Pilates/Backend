package com.onePilates.agendamento.config;

import com.onePilates.agendamento.ausencia.conflito.ConflitoAusenciaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Rotina das aulas sem professor por ausência: lembra a gestão 24h antes do prazo e cancela as aulas cujo prazo
 * venceu sem substituto. Para desligar (por exemplo em um segundo servidor): {@code app.ausencia.rotina-ativa=false}.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.ausencia.rotina-ativa", havingValue = "true", matchIfMissing = true)
public class ConflitoAusenciaScheduler {

    private static final Logger logger = LoggerFactory.getLogger(ConflitoAusenciaScheduler.class);

    private final ConflitoAusenciaService service;

    public ConflitoAusenciaScheduler(ConflitoAusenciaService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${app.ausencia.intervalo-ms:300000}",
            initialDelayString = "${app.ausencia.atraso-inicial-ms:90000}")
    public void executar() {
        try {
            service.enviarLembretes();
        } catch (Exception e) {
            logger.error("Falha ao enviar lembretes de substituição", e);
        }
        for (Long id : service.vencidos()) {
            try {
                service.cancelarVencido(id);
            } catch (Exception e) {
                logger.error("Falha ao cancelar a aula do alerta de ausência {}", id, e);
            }
        }
    }
}
