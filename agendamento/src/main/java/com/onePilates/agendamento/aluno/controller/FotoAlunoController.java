package com.onePilates.agendamento.aluno.controller;

import com.onePilates.agendamento.aluno.service.FotoAlunoService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** Foto de perfil do aluno: o próprio aluno (portal) ou a secretaria/administração. */
@RestController
public class FotoAlunoController {

    private final FotoAlunoService service;

    public FotoAlunoController(FotoAlunoService service) {
        this.service = service;
    }

    @PostMapping(value = "/api/aluno/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('ALUNO')")
    @Operation(summary = "O aluno troca a própria foto")
    public Map<String, String> minhaFoto(@RequestParam("arquivo") MultipartFile arquivo, Authentication auth) {
        return Map.of("foto", service.atualizarPorEmail(auth.getName(), arquivo));
    }

    @DeleteMapping("/api/aluno/foto")
    @PreAuthorize("hasAuthority('ALUNO')")
    public ResponseEntity<Void> removerMinhaFoto(Authentication auth) {
        service.removerPorEmail(auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/alunos/{id}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "A secretaria troca a foto do aluno")
    public Map<String, String> fotoDoAluno(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo) {
        return Map.of("foto", service.atualizar(id, arquivo));
    }

    @DeleteMapping("/api/alunos/{id}/foto")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    public ResponseEntity<Void> removerFotoDoAluno(@PathVariable Long id) {
        service.remover(id);
        return ResponseEntity.noContent().build();
    }
}
