package com.onePilates.agendamento.aluno.service;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.anexo.AnexoDiagnosticoService;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.imagem.service.ImagemService;
import com.onePilates.agendamento.model.Aluno;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

/** Foto de perfil do aluno, tirada pela câmera ou escolhida na galeria (pelo próprio aluno ou pela secretaria). */
@Service
public class FotoAlunoService {

    private static final Logger logger = LoggerFactory.getLogger(FotoAlunoService.class);
    private static final long TAMANHO_MAXIMO = 10L * 1024 * 1024;
    private static final Map<String, String> EXTENSOES = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/heic", "heic");

    private final AlunoRepository alunoRepository;
    private final ImagemService imagemService;

    public FotoAlunoService(AlunoRepository alunoRepository, ImagemService imagemService) {
        this.alunoRepository = alunoRepository;
        this.imagemService = imagemService;
    }

    @Transactional
    public String atualizar(Long alunoId, MultipartFile arquivo) {
        return trocar(porId(alunoId), arquivo);
    }

    @Transactional
    public String atualizarPorEmail(String email, MultipartFile arquivo) {
        return trocar(porEmail(email), arquivo);
    }

    @Transactional
    public void remover(Long alunoId) {
        apagar(porId(alunoId));
    }

    @Transactional
    public void removerPorEmail(String email) {
        apagar(porEmail(email));
    }

    /** Ao excluir o aluno: apaga o arquivo, se houver. */
    public void apagarArquivo(Aluno aluno) {
        apagarSemFalhar(aluno.getFoto());
    }

    private String trocar(Aluno aluno, MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw new OperacaoInvalidaException("Escolha uma foto");
        }
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new OperacaoInvalidaException("A foto deve ter no máximo 10 MB");
        }
        String tipo;
        try {
            tipo = AnexoDiagnosticoService.tipoReal(arquivo.getBytes());
        } catch (IOException e) {
            throw new OperacaoInvalidaException("Não foi possível ler a foto");
        }
        String extensao = tipo == null ? null : EXTENSOES.get(tipo);
        if (extensao == null) {
            throw new OperacaoInvalidaException("Envie uma foto JPG, PNG, WEBP ou HEIC");
        }
        String anterior = aluno.getFoto();
        aluno.setFoto(imagemService.uploadFotoAluno(arquivo, aluno.getId(), extensao));
        alunoRepository.save(aluno);
        apagarSemFalhar(anterior);
        return aluno.getFoto();
    }

    private void apagar(Aluno aluno) {
        String anterior = aluno.getFoto();
        aluno.setFoto(null);
        alunoRepository.save(aluno);
        apagarSemFalhar(anterior);
    }

    private void apagarSemFalhar(String caminho) {
        if (caminho == null) return;
        try {
            imagemService.removerObjeto(caminho);
        } catch (RuntimeException e) {
            logger.warn("Não foi possível apagar a foto antiga do aluno: {}", e.getMessage());
        }
    }

    private Aluno porId(Long id) {
        return alunoRepository.findById(id).orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"));
    }

    private Aluno porEmail(String email) {
        return alunoRepository.findByEmail(email)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Aluno não encontrado"));
    }
}
