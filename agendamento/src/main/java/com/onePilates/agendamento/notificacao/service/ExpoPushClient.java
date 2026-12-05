package com.onePilates.agendamento.notificacao.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Envia push pelo serviço do Expo (que entrega via FCM/APNs). Não bloqueia quem chamou: o envio é assíncrono
 * e uma falha só gera log, porque a notificação continua salva no sininho.
 */
@Component
public class ExpoPushClient {

    private static final Logger logger = LoggerFactory.getLogger(ExpoPushClient.class);

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String url;
    private final boolean ativo;

    @Autowired
    public ExpoPushClient(ObjectMapper mapper,
                          @Value("${app.push.url:https://exp.host/--/api/v2/push/send}") String url,
                          @Value("${app.push.ativo:true}") boolean ativo) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), mapper, url, ativo);
    }

    ExpoPushClient(HttpClient http, ObjectMapper mapper, String url, boolean ativo) {
        this.http = http;
        this.mapper = mapper;
        this.url = url;
        this.ativo = ativo;
    }

    static List<Map<String, Object>> mensagens(List<String> tokens, String titulo, String corpo, Map<String, Object> dados) {
        List<Map<String, Object>> lista = new ArrayList<>();
        for (String token : tokens) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("to", token);
            m.put("title", titulo);
            m.put("body", corpo);
            m.put("sound", "default");
            m.put("channelId", "default");
            m.put("priority", "high");
            m.put("data", dados);
            lista.add(m);
        }
        return lista;
    }

    /** @return true se a requisição foi disparada */
    public boolean enviar(List<String> tokens, String titulo, String corpo, Map<String, Object> dados) {
        if (!ativo || tokens == null || tokens.isEmpty()) {
            return false;
        }
        try {
            String json = mapper.writeValueAsString(mensagens(tokens, titulo, corpo, dados));
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            http.sendAsync(req, HttpResponse.BodyHandlers.ofString())
                    .thenAccept(r -> {
                        if (r.statusCode() >= 300) {
                            logger.warn("[push] Expo respondeu {}: {}", r.statusCode(), r.body());
                        } else {
                            logger.debug("[push] {} push(es) aceito(s) pelo Expo", tokens.size());
                        }
                    })
                    .exceptionally(e -> {
                        logger.warn("[push] Falha ao enviar push: {}", e.getMessage());
                        return null;
                    });
            return true;
        } catch (Exception e) {
            logger.warn("[push] Push não enviado: {}", e.getMessage());
            return false;
        }
    }
}
