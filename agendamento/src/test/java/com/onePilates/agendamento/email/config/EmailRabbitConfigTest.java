package com.onePilates.agendamento.email.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Queue;

import static org.junit.jupiter.api.Assertions.*;

class EmailRabbitConfigTest {

    @Test
    void declaraFilaDuravelComONomeConfigurado() {
        Queue fila = new EmailRabbitConfig().emailQueue("email.queue");
        assertEquals("email.queue", fila.getName());
        assertTrue(fila.isDurable());
        assertFalse(fila.isAutoDelete());
    }
}
