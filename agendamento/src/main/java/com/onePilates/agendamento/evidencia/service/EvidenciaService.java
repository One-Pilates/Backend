package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.dto.StatusPesquisaEvidencia;
import com.onePilates.agendamento.evidencia.dto.TemaClinicoDTO;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.evidencia.repository.PesquisaEvidenciaRepository;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.PesquisaEvidencia;
import com.onePilates.agendamento.model.enums.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Pesquisa na base de evidências (NF-01): junta o diagnóstico do aluno e o texto do professor,
 * traduz para termos clínicos em inglês, chama buscar_estudos_para_aula e pede à IA um resumo
 * e sugestões de exercícios apoiadas nos estudos devolvidos. Cada pesquisa fica auditada.
 */
@Service
public class EvidenciaService {

    private static final Logger log = LoggerFactory.getLogger(EvidenciaService.class);
    public static final String AVISO = "Sugestões de apoio; a decisão final da aula é do professor.";
    static final Set<String> GRUPOS_VALIDOS = Set.of("pilates", "fisioterapia", "mobilidade", "forca");
    private static final int LIMITE_PADRAO = 5;

    private final AcessoAlunoService acessoAlunoService;
    private final AlunoDiagnosticoRepository diagnosticoRepository;
    private final PesquisaEvidenciaRepository pesquisaRepository;
    private final EspecialidadeRepository especialidadeRepository;
    private final ExtratorTemaClinico extrator;
    private final EstudosEtlRepository estudosRepository;
    private final RedatorEvidencias redator;

    public EvidenciaService(AcessoAlunoService acessoAlunoService,
                            AlunoDiagnosticoRepository diagnosticoRepository,
                            PesquisaEvidenciaRepository pesquisaRepository,
                            EspecialidadeRepository especialidadeRepository,
                            ExtratorTemaClinico extrator,
                            EstudosEtlRepository estudosRepository,
                            RedatorEvidencias redator) {
        this.acessoAlunoService = acessoAlunoService;
        this.diagnosticoRepository = diagnosticoRepository;
        this.pesquisaRepository = pesquisaRepository;
        this.especialidadeRepository = especialidadeRepository;
        this.extrator = extrator;
        this.estudosRepository = estudosRepository;
        this.redator = redator;
    }

    public PesquisaEvidenciaResponseDTO pesquisar(PesquisaEvidenciaRequestDTO pedido, Funcionario usuario) {
        if (usuario.getRole() != Role.PROFESSOR && usuario.getRole() != Role.ADMINISTRADOR) {
            throw new AccessDeniedException("Só professores e administradores pesquisam evidências");
        }
        Aluno aluno = pedido.alunoId() == null ? null
                : acessoAlunoService.exigirAcesso(usuario, pedido.alunoId(), false);

        String textoClinico = montarTextoClinico(aluno, pedido);
        if (textoClinico.isBlank()) {
            throw new OperacaoInvalidaException(aluno == null
                    ? "Descreva a condição ou o tema que quer pesquisar."
                    : "O aluno não tem diagnóstico ativo cadastrado. Cadastre um diagnóstico ou descreva o tema da pesquisa.");
        }

        List<String> grupos = normalizarGrupos(pedido.grupos());
        int limite = pedido.limite() == null ? LIMITE_PADRAO : Math.max(1, Math.min(10, pedido.limite()));
        String especialidade = pedido.especialidadeId() == null ? null
                : especialidadeRepository.findById(pedido.especialidadeId()).map(e -> e.getNome()).orElse(null);

        TemaClinicoDTO tema = extrator.extrair(textoClinico);
        Integer idade = idadeDoAluno(aluno);
        if (idade == null) {
            idade = tema.idade();
        }

        if (tema.semTermoClinico() || tema.tema() == null) {
            PesquisaEvidenciaResponseDTO resposta = new PesquisaEvidenciaResponseDTO(
                    StatusPesquisaEvidencia.SEM_TERMO_CLINICO,
                    "Não encontrei uma condição clínica no texto. Cite a região do corpo ou a condição (ex.: dor lombar, artrose no joelho).",
                    null, idade, grupos, AVISO, null, List.of(), List.of());
            auditar(usuario, aluno, textoClinico, null, idade, grupos, limite, List.of(), resposta.status());
            return resposta;
        }

        List<EstudoEvidenciaDTO> estudos = estudosRepository.buscar(
                tema.tema(), grupos.isEmpty() ? null : String.join(",", grupos), idade, limite);

        RedatorEvidencias.Redacao redacao = redator.redigir(textoClinico, especialidade, estudos, tema.urgencia());

        StatusPesquisaEvidencia status;
        String mensagem;
        if (tema.urgencia()) {
            status = StatusPesquisaEvidencia.URGENCIA;
            mensagem = "O texto indica um possível sinal de urgência. Recomende avaliação presencial com um profissional de saúde antes de prescrever exercícios.";
        } else if (estudos.isEmpty()) {
            status = StatusPesquisaEvidencia.SEM_RESULTADOS;
            mensagem = "A base de evidências não tem estudos para \"" + tema.tema() + "\". Tente outros termos ou outra região do corpo.";
        } else {
            status = StatusPesquisaEvidencia.OK;
            mensagem = "Encontrei " + estudos.size() + (estudos.size() == 1 ? " estudo" : " estudos") + " na base de evidências.";
        }

        auditar(usuario, aluno, textoClinico, tema.tema(), idade, grupos, limite, estudos, status);
        return new PesquisaEvidenciaResponseDTO(status, mensagem, tema.tema(), idade, grupos, AVISO,
                redacao.resumo(), estudos, tema.urgencia() ? List.of() : redacao.sugestoes());
    }

    /** Só a parte clínica (condição, região, descrição e o texto do professor): o nome do aluno não entra. */
    String montarTextoClinico(Aluno aluno, PesquisaEvidenciaRequestDTO pedido) {
        List<String> partes = new ArrayList<>();
        if (aluno != null) {
            for (AlunoDiagnostico d : diagnosticoRepository.findByAlunoIdAndAtivoTrueOrderByDataRegistroDesc(aluno.getId())) {
                StringBuilder sb = new StringBuilder(d.getCondicao());
                if (d.getRegiaoCorporal() != null) {
                    sb.append(" (região: ").append(d.getRegiaoCorporal().name().toLowerCase(Locale.ROOT).replace('_', ' ')).append(')');
                }
                if (d.getDescricao() != null && !d.getDescricao().isBlank()) {
                    sb.append(". ").append(d.getDescricao().trim());
                }
                partes.add(sb.toString());
            }
            if (Boolean.TRUE.equals(aluno.getAlunoComLimitacoesFisicas())) {
                partes.add("aluno com limitações físicas");
            }
        }
        if (pedido.tema() != null && !pedido.tema().isBlank()) {
            partes.add(pedido.tema().trim());
        }
        if (pedido.complemento() != null && !pedido.complemento().isBlank()) {
            partes.add(pedido.complemento().trim());
        }
        String texto = String.join(". ", partes);
        if (aluno != null && aluno.getNome() != null) {
            // garante que o nome não vá para o modelo, mesmo se alguém o escreveu na descrição
            for (String parte : aluno.getNome().trim().split("\\s+")) {
                if (parte.length() > 2) {
                    texto = texto.replaceAll("(?i)\\b" + java.util.regex.Pattern.quote(parte) + "\\b", "[aluno]");
                }
            }
        }
        return texto;
    }

    static List<String> normalizarGrupos(List<String> grupos) {
        if (grupos == null) {
            return List.of();
        }
        return grupos.stream()
                .filter(g -> g != null)
                .map(g -> ExtratorTemaClinico.semAcento(g).trim().toLowerCase(Locale.ROOT))
                .filter(GRUPOS_VALIDOS::contains)
                .distinct()
                .collect(Collectors.toList());
    }

    static Integer idadeDoAluno(Aluno aluno) {
        if (aluno == null || aluno.getDataNascimento() == null) {
            return null;
        }
        int idade = Period.between(aluno.getDataNascimento(), LocalDate.now()).getYears();
        return idade > 0 && idade < 120 ? idade : null;
    }

    private void auditar(Funcionario usuario, Aluno aluno, String texto, String termos, Integer idade,
                         List<String> grupos, int limite, List<EstudoEvidenciaDTO> estudos, StatusPesquisaEvidencia status) {
        try {
            PesquisaEvidencia p = new PesquisaEvidencia();
            p.setUsuario(usuario);
            p.setAluno(aluno);
            p.setTextoOriginal(texto);
            p.setTermosIngles(termos);
            p.setIdade(idade);
            p.setGrupos(grupos.isEmpty() ? null : String.join(",", grupos));
            p.setLimite(limite);
            p.setQuantidadeResultados(estudos.size());
            p.setLinks(estudos.stream().map(EstudoEvidenciaDTO::link).collect(Collectors.joining("\n")));
            p.setStatus(status.name());
            p.setCriadoEm(LocalDateTime.now());
            pesquisaRepository.save(p);
        } catch (RuntimeException ex) {
            log.error("[EVIDENCIAS] Falha ao gravar a auditoria da pesquisa", ex);
        }
    }
}
