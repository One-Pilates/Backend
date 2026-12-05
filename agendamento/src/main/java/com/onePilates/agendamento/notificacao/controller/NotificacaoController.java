package com.onePilates.agendamento.notificacao.controller;

import com.onePilates.agendamento.notificacao.dto.DispositivoDTO;
import com.onePilates.agendamento.notificacao.dto.NotificacaoDTO;
import com.onePilates.agendamento.notificacao.service.NotificacaoService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Sininho e push de qualquer usuário logado; cada um só vê as próprias notificações. */
@RestController
@RequestMapping("/api/notificacoes")
@PreAuthorize("isAuthenticated()")
public class NotificacaoController {

    private final NotificacaoService service;

    public NotificacaoController(NotificacaoService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Últimas 50 notificações do usuário logado, da mais nova para a mais antiga")
    public ResponseEntity<List<NotificacaoDTO>> listar(Authentication auth) {
        return ResponseEntity.ok(service.listar(auth));
    }

    @GetMapping("/nao-lidas")
    @Operation(summary = "Quantidade de notificações não lidas (número do sininho)")
    public ResponseEntity<Map<String, Long>> naoLidas(Authentication auth) {
        return ResponseEntity.ok(Map.of("naoLidas", service.contarNaoLidas(auth)));
    }

    @PatchMapping("/{id}/lida")
    public ResponseEntity<Void> marcarComoLida(@PathVariable Long id, Authentication auth) {
        service.marcarComoLida(auth, id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/lidas")
    public ResponseEntity<Map<String, Integer>> marcarTodas(Authentication auth) {
        return ResponseEntity.ok(Map.of("marcadas", service.marcarTodasComoLidas(auth)));
    }

    @PostMapping("/dispositivos")
    @Operation(summary = "Registra o token Expo Push do celular para receber notificações nativas")
    public ResponseEntity<Void> registrarDispositivo(@RequestBody DispositivoDTO dto, Authentication auth) {
        service.registrarDispositivo(auth, dto == null ? null : dto.token());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/dispositivos")
    @Operation(summary = "Remove o token do celular (logout)")
    public ResponseEntity<Void> removerDispositivo(@RequestParam String token, Authentication auth) {
        service.removerDispositivo(auth, token);
        return ResponseEntity.noContent().build();
    }
}
