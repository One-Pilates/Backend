package com.onePilates.agendamento.email.config;

import org.springframework.amqp.core.Queue;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Declara a fila de e-mails também no backend. O envio usa o exchange padrão, que descarta a
 * mensagem quando a fila não existe; declarando-a aqui (durável, igual ao Email-service), os
 * e-mails ficam guardados até o Email-service subir e consumir.
 */
@Configuration
public class EmailRabbitConfig {

    @Bean
    public Queue emailQueue(@Value("${app.rabbitmq.email-queue}") String nome) {
        return new Queue(nome, true);
    }
}
