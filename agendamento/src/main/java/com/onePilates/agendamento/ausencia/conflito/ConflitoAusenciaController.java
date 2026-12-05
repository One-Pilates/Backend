package com.onePilates.agendamento.ausencia.conflito;

import com.onePilates.agendamento.ausencia.conflito.dto.CancelarConflitoDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.ConflitoAusenciaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.HistoricoAulaDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.SubstituirDTO;
import com.onePilates.agendamento.ausencia.conflito.dto.SubstitutoDTO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ConflitoAusenciaController {

    private final ConflitoAusenciaService service;

    public ConflitoAusenciaController(ConflitoAusenciaService service) {
        this.service = service;
    }

    @GetMapping("/conflitos-ausencia")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Aulas aguardando professor substituto, do prazo mais próximo ao mais distante")
    public ResponseEntity<List<ConflitoAusenciaDTO>> pendentes() {
        return ResponseEntity.ok(service.pendentes());
    }

    @GetMapping("/conflitos-ausencia/{id}/substitutos")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Professores livres no horário e que atendem a especialidade da aula")
    public ResponseEntity<List<SubstitutoDTO>> substitutos(@PathVariable Long id) {
        return ResponseEntity.ok(service.substitutos(id));
    }

    @PostMapping("/conflitos-ausencia/{id}/substituir")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Designa o professor substituto; os alunos e o novo professor são avisados")
    public ResponseEntity<ConflitoAusenciaDTO> substituir(@PathVariable Long id, @Valid @RequestBody SubstituirDTO dto) {
        return ResponseEntity.ok(service.substituir(id, dto.professorId()));
    }

    @PostMapping("/conflitos-ausencia/{id}/cancelar")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA')")
    @Operation(summary = "Cancela agora a aula sem professor; o crédito volta aos alunos")
    public ResponseEntity<Map<String, String>> cancelar(@PathVariable Long id,
                                                        @Valid @RequestBody(required = false) CancelarConflitoDTO dto) {
        service.cancelar(id, dto == null ? null : dto.motivo());
        return ResponseEntity.ok(Map.of("mensagem", "Aula cancelada"));
    }

    @GetMapping("/agendamentos/{id}/historico")
    @PreAuthorize("hasAnyAuthority('ADMINISTRADOR', 'SECRETARIA', 'PROFESSOR')")
    @Operation(summary = "Quem trocou o professor, cancelou ou alterou a aula, e por quê")
    public ResponseEntity<List<HistoricoAulaDTO>> historico(@PathVariable Long id) {
        return ResponseEntity.ok(service.historico(id));
    }
}
