package com.onePilates.agendamento.anexo;

import com.onePilates.agendamento.anexo.dto.AnexoDiagnosticoDTO;
import com.onePilates.agendamento.anexo.dto.ArquivoAnexo;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.evidencia.service.AcessoAlunoService;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.AnexoDiagnostico;
import com.onePilates.agendamento.model.Funcionario;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Exames e laudos anexados aos diagnósticos. Mesma regra de acesso dos diagnósticos (professor do aluno,
 * secretaria e administração). Aceita só fotos (JPEG, PNG, WEBP, HEIC) e PDF, conferindo o conteúdo do arquivo
 * e não apenas o tipo informado pelo celular.
 */
@Service
public class AnexoDiagnosticoService {

    static final Map<String, String> EXTENSOES = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/heic", "heic", "application/pdf", "pdf");

    private final AnexoDiagnosticoRepository repository;
    private final AlunoDiagnosticoRepository diagnosticoRepository;
    private final AcessoAlunoService acessoAlunoService;
    private final ArmazenamentoAnexos armazenamento;
    private final long tamanhoMaximoBytes;
    private final int maximoPorDiagnostico;

    public AnexoDiagnosticoService(AnexoDiagnosticoRepository repository, AlunoDiagnosticoRepository diagnosticoRepository,
                                   AcessoAlunoService acessoAlunoService, ArmazenamentoAnexos armazenamento,
                                   @Value("${app.anexos.tamanho-maximo-mb:10}") int tamanhoMaximoMb,
                                   @Value("${app.anexos.maximo-por-diagnostico:20}") int maximoPorDiagnostico) {
        this.repository = repository;
        this.diagnosticoRepository = diagnosticoRepository;
        this.acessoAlunoService = acessoAlunoService;
        this.armazenamento = armazenamento;
        this.tamanhoMaximoBytes = tamanhoMaximoMb * 1024L * 1024L;
        this.maximoPorDiagnostico = maximoPorDiagnostico;
    }

    public List<AnexoDiagnosticoDTO> listar(Long alunoId, Long diagnosticoId, Funcionario usuario) {
        exigirDiagnostico(alunoId, diagnosticoId, usuario);
        return repository.findByAlunoIdAndDiagnosticoIdOrderByCriadoEmDesc(alunoId, diagnosticoId).stream()
                .map(AnexoDiagnosticoDTO::de).toList();
    }

    @Transactional
    public AnexoDiagnosticoDTO enviar(Long alunoId, Long diagnosticoId, MultipartFile arquivo, Funcionario usuario) {
        exigirDiagnostico(alunoId, diagnosticoId, usuario);
        if (arquivo == null || arquivo.isEmpty()) {
            throw new OperacaoInvalidaException("Escolha um arquivo para anexar");
        }
        if (arquivo.getSize() > tamanhoMaximoBytes) {
            throw new OperacaoInvalidaException("O arquivo passa do limite de " + (tamanhoMaximoBytes / 1024 / 1024) + " MB");
        }
        if (repository.countByDiagnosticoId(diagnosticoId) >= maximoPorDiagnostico) {
            throw new OperacaoInvalidaException("Este diagnóstico já tem " + maximoPorDiagnostico + " anexos. Remova algum antes.");
        }
        byte[] conteudo = bytes(arquivo);
        String tipo = tipoReal(conteudo);
        if (tipo == null) {
            throw new OperacaoInvalidaException("Envie uma foto (JPG, PNG, WEBP ou HEIC) ou um PDF");
        }

        AnexoDiagnostico a = new AnexoDiagnostico();
        a.setAlunoId(alunoId);
        a.setDiagnosticoId(diagnosticoId);
        a.setNomeOriginal(nomeSeguro(arquivo.getOriginalFilename(), tipo));
        a.setTipoConteudo(tipo);
        a.setTamanho((long) conteudo.length);
        a.setCriadoEm(LocalDateTime.now());
        a.setCriadoPor(usuario == null ? null : usuario.getNome());
        a.setArquivo(armazenamento.salvar(alunoId, conteudo));
        return AnexoDiagnosticoDTO.de(repository.save(a));
    }

    public ArquivoAnexo baixar(Long alunoId, Long diagnosticoId, Long anexoId, Funcionario usuario) {
        exigirDiagnostico(alunoId, diagnosticoId, usuario);
        AnexoDiagnostico a = buscar(alunoId, diagnosticoId, anexoId);
        return new ArquivoAnexo(a.getNomeOriginal(), a.getTipoConteudo(), armazenamento.ler(a.getArquivo()));
    }

    @Transactional
    public void excluir(Long alunoId, Long diagnosticoId, Long anexoId, Funcionario usuario) {
        exigirDiagnostico(alunoId, diagnosticoId, usuario);
        AnexoDiagnostico a = buscar(alunoId, diagnosticoId, anexoId);
        repository.delete(a);
        armazenamento.apagar(a.getArquivo());
    }

    /** Chamado ao excluir o diagnóstico (o acesso já foi conferido). */
    @Transactional
    public void removerDoDiagnostico(Long diagnosticoId) {
        remover(repository.findByDiagnosticoId(diagnosticoId));
    }

    /** Chamado ao excluir o aluno. */
    @Transactional
    public void removerDoAluno(Long alunoId) {
        remover(repository.findByAlunoId(alunoId));
    }

    private void remover(List<AnexoDiagnostico> anexos) {
        if (anexos.isEmpty()) {
            return;
        }
        repository.deleteAll(anexos);
        anexos.forEach(a -> armazenamento.apagar(a.getArquivo()));
    }

    private void exigirDiagnostico(Long alunoId, Long diagnosticoId, Funcionario usuario) {
        acessoAlunoService.exigirAcesso(usuario, alunoId, true);
        if (diagnosticoRepository.findByIdAndAlunoId(diagnosticoId, alunoId).isEmpty()) {
            throw new EntidadeNaoEncontradaException("Diagnóstico não encontrado para este aluno");
        }
    }

    private AnexoDiagnostico buscar(Long alunoId, Long diagnosticoId, Long anexoId) {
        return repository.findByIdAndAlunoIdAndDiagnosticoId(anexoId, alunoId, diagnosticoId)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Anexo não encontrado"));
    }

    private static byte[] bytes(MultipartFile arquivo) {
        try {
            return arquivo.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler o arquivo enviado", e);
        }
    }

    /** Descobre o tipo pelos primeiros bytes (assinatura do formato). Devolve null se não for um tipo aceito. */
    public static String tipoReal(byte[] b) {
        if (comeca(b, 0, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (comeca(b, 0, 0x89, 'P', 'N', 'G')) return "image/png";
        if (comeca(b, 0, '%', 'P', 'D', 'F')) return "application/pdf";
        if (comeca(b, 0, 'R', 'I', 'F', 'F') && comeca(b, 8, 'W', 'E', 'B', 'P')) return "image/webp";
        if (comeca(b, 4, 'f', 't', 'y', 'p') && b.length >= 12) {
            String marca = new String(Arrays.copyOfRange(b, 8, 12), StandardCharsets.US_ASCII);
            if (marca.startsWith("hei") || marca.startsWith("hev") || marca.equals("mif1") || marca.equals("msf1")) {
                return "image/heic";
            }
        }
        return null;
    }

    private static boolean comeca(byte[] b, int desde, int... assinatura) {
        if (b.length < desde + assinatura.length) return false;
        for (int i = 0; i < assinatura.length; i++) {
            if ((b[desde + i] & 0xFF) != assinatura[i]) return false;
        }
        return true;
    }

    /** Tira caminho e caracteres estranhos do nome e garante a extensão do tipo real. */
    static String nomeSeguro(String original, String tipo) {
        String ext = EXTENSOES.get(tipo);
        String nome = original == null ? "" : original.replace('\\', '/');
        nome = nome.substring(nome.lastIndexOf('/') + 1).replaceAll("[^\\p{L}\\p{N} ._()-]", "").trim();
        int ponto = nome.lastIndexOf('.');
        String base = ponto >= 0 ? nome.substring(0, ponto) : nome;
        if (base.isBlank()) base = "anexo";
        if (base.length() > 150) base = base.substring(0, 150);
        return base + "." + ext;
    }
}
