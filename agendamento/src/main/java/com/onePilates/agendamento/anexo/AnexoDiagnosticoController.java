package com.onePilates.agendamento.anexo;

import com.onePilates.agendamento.anexo.dto.AnexoDiagnosticoDTO;
import com.onePilates.agendamento.anexo.dto.ArquivoAnexo;
import com.onePilates.agendamento.auth.security.UsuarioLogado;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Exames e laudos dos diagnósticos. O download exige o token e confere o acesso ao aluno a cada pedido. */
@RestController
@RequestMapping("/api/alunos/{alunoId}/diagnosticos/{diagnosticoId}/anexos")
@PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
public class AnexoDiagnosticoController {

    private final AnexoDiagnosticoService service;
    private final UsuarioLogado usuarioLogado;

    public AnexoDiagnosticoController(AnexoDiagnosticoService service, UsuarioLogado usuarioLogado) {
        this.service = service;
        this.usuarioLogado = usuarioLogado;
    }

    @GetMapping
    @Operation(summary = "Lista os anexos (exames, laudos) do diagnóstico")
    public List<AnexoDiagnosticoDTO> listar(@PathVariable Long alunoId, @PathVariable Long diagnosticoId,
                                            Authentication auth) {
        return service.listar(alunoId, diagnosticoId, usuarioLogado.funcionario(auth));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Anexa uma foto ou PDF ao diagnóstico")
    public ResponseEntity<AnexoDiagnosticoDTO> enviar(@PathVariable Long alunoId, @PathVariable Long diagnosticoId,
                                                      @RequestParam("arquivo") MultipartFile arquivo, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.enviar(alunoId, diagnosticoId, arquivo, usuarioLogado.funcionario(auth)));
    }

    @GetMapping("/{anexoId}/arquivo")
    @Operation(summary = "Baixa o arquivo do anexo")
    public ResponseEntity<byte[]> baixar(@PathVariable Long alunoId, @PathVariable Long diagnosticoId,
                                         @PathVariable Long anexoId, Authentication auth) {
        ArquivoAnexo a = service.baixar(alunoId, diagnosticoId, anexoId, usuarioLogado.funcionario(auth));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.tipo()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(a.nome(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(a.conteudo());
    }

    @DeleteMapping("/{anexoId}")
    public ResponseEntity<Void> excluir(@PathVariable Long alunoId, @PathVariable Long diagnosticoId,
                                        @PathVariable Long anexoId, Authentication auth) {
        service.excluir(alunoId, diagnosticoId, anexoId, usuarioLogado.funcionario(auth));
        return ResponseEntity.noContent().build();
    }
}
