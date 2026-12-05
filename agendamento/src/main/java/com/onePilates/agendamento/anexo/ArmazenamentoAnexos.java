package com.onePilates.agendamento.anexo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Pasta privada dos anexos de saúde. Não é servida por nenhum handler estático: o arquivo só é lido pelo
 * serviço depois de conferir o acesso. O nome gravado é um UUID, sem nada do nome original.
 */
@Component
public class ArmazenamentoAnexos {

    private final Path raiz;

    public ArmazenamentoAnexos(@Value("${app.anexos.diretorio:anexos-saude}") String diretorio) {
        this.raiz = Path.of(diretorio).toAbsolutePath().normalize();
    }

    /** Grava o conteúdo e devolve o caminho relativo (aluno/uuid). */
    public String salvar(Long alunoId, byte[] conteudo) {
        String relativo = alunoId + "/" + UUID.randomUUID();
        Path destino = resolver(relativo);
        try {
            Files.createDirectories(destino.getParent());
            Files.write(destino, conteudo);
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível gravar o anexo", e);
        }
        return relativo;
    }

    public byte[] ler(String relativo) {
        try {
            return Files.readAllBytes(resolver(relativo));
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível ler o anexo", e);
        }
    }

    /** Apaga sem falhar se o arquivo já não existir. */
    public void apagar(String relativo) {
        try {
            Files.deleteIfExists(resolver(relativo));
        } catch (IOException e) {
            throw new UncheckedIOException("Não foi possível apagar o anexo", e);
        }
    }

    Path resolver(String relativo) {
        Path p = raiz.resolve(relativo).normalize();
        if (!p.startsWith(raiz) || p.equals(raiz)) {
            throw new IllegalArgumentException("Caminho de anexo inválido");
        }
        return p;
    }
}
