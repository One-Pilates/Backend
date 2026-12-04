package com.onePilates.agendamento.ia.tool;

import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.dto.SugestaoExercicioDTO;
import com.onePilates.agendamento.evidencia.service.EvidenciaService;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.enums.Role;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pesquisa na base de evidências (estudos da PubMed) a partir do diagnóstico de um aluno ou de um tema. */
@Component
public class BuscarEvidenciasTool implements FerramentaIA {

    private final EvidenciaService evidenciaService;
    private final FuncionarioRepository funcionarioRepository;

    public BuscarEvidenciasTool(EvidenciaService evidenciaService, FuncionarioRepository funcionarioRepository) {
        this.evidenciaService = evidenciaService;
        this.funcionarioRepository = funcionarioRepository;
    }

    @Override
    public String nome() { return "buscar_evidencias"; }

    @Override
    public String descricao() {
        return "Busca até 5 estudos científicos (PubMed) da base de evidências do estúdio sobre o diagnóstico de um aluno "
                + "ou sobre um tema clínico, com resumo e sugestões de exercícios. Use quando o professor pedir estudos, "
                + "artigos, evidências ou exercícios para uma condição. Cite só os títulos e links devolvidos.";
    }

    @Override
    public Map<String, Object> parametros() {
        return Map.of(
                "type", "object",
                "properties", Map.of(
                        "alunoId", Map.of("type", "integer", "description", "Id do aluno (use buscar_alunos). Opcional se houver tema"),
                        "tema", Map.of("type", "string", "description", "Condição ou tema clínico em português, ex.: dor lombar crônica"),
                        "complemento", Map.of("type", "string", "description", "Foco adicional, ex.: fortalecimento de core")));
    }

    @Override
    public Set<Role> rolesPermitidas() {
        return EnumSet.of(Role.ADMINISTRADOR, Role.PROFESSOR);
    }

    @Override
    public Object executar(Map<String, Object> argumentos, ContextoUsuario usuario) {
        Funcionario funcionario = funcionarioRepository.findById(usuario.usuarioId()).orElse(null);
        if (funcionario == null) {
            return Map.of("erro", "Usuário não encontrado");
        }
        Long alunoId = argumentos.get("alunoId") == null ? null : ArgumentosTool.longObrigatorio(argumentos, "alunoId");
        String tema = argumentos.get("tema") == null ? null : String.valueOf(argumentos.get("tema"));
        String complemento = argumentos.get("complemento") == null ? null : String.valueOf(argumentos.get("complemento"));
        if (alunoId == null && (tema == null || tema.isBlank())) {
            return Map.of("erro", "Informe o alunoId ou o tema da pesquisa");
        }
        PesquisaEvidenciaResponseDTO r = evidenciaService.pesquisar(
                new PesquisaEvidenciaRequestDTO(alunoId, complemento, tema, null, null, 5), funcionario);

        List<Map<String, Object>> estudos = new ArrayList<>();
        for (EstudoEvidenciaDTO e : r.estudos()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("numero", e.indice());
            m.put("titulo", e.tituloExibicao());
            m.put("tipo", e.tipoReferencia());
            m.put("ano", e.ano());
            m.put("link", e.link());
            estudos.add(m);
        }
        List<Map<String, Object>> sugestoes = new ArrayList<>();
        for (SugestaoExercicioDTO s : r.sugestoesExercicios()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("exercicio", s.nome());
            m.put("descricao", s.descricao());
            m.put("cuidados", s.cuidados());
            m.put("estudoApoio", s.estudoApoio());
            sugestoes.add(m);
        }
        Map<String, Object> resposta = new LinkedHashMap<>();
        resposta.put("status", r.status().name());
        resposta.put("mensagem", r.mensagem());
        resposta.put("termosUsados", r.termosUsados());
        resposta.put("aviso", r.aviso());
        resposta.put("resumo", r.resumoIA());
        resposta.put("estudos", estudos);
        resposta.put("sugestoesExercicios", sugestoes);
        return resposta;
    }
}
