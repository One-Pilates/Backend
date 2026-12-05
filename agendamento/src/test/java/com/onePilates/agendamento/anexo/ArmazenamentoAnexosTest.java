package com.onePilates.agendamento.anexo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ArmazenamentoAnexosTest {

    @TempDir
    Path pasta;

    @Test
    void salvaLeEApaga() {
        ArmazenamentoAnexos a = new ArmazenamentoAnexos(pasta.toString());
        String rel = a.salvar(4L, new byte[]{1, 2, 3});

        assertTrue(rel.startsWith("4/"));
        assertTrue(Files.exists(pasta.resolve(rel)));
        assertArrayEquals(new byte[]{1, 2, 3}, a.ler(rel));

        a.apagar(rel);
        assertFalse(Files.exists(pasta.resolve(rel)));
        a.apagar(rel); // já apagado: não falha
    }

    @Test
    void recusaCaminhoForaDaPasta() {
        ArmazenamentoAnexos a = new ArmazenamentoAnexos(pasta.toString());
        assertThrows(IllegalArgumentException.class, () -> a.ler("../segredo"));
        assertThrows(IllegalArgumentException.class, () -> a.apagar("4/../.."));
    }

    @Test
    void falhasDeDiscoViramErro() throws Exception {
        Path arquivo = Files.writeString(pasta.resolve("ocupado"), "x");
        // a "pasta" é um arquivo: não dá para criar subpastas nem ler
        ArmazenamentoAnexos a = new ArmazenamentoAnexos(arquivo.toString());
        assertThrows(UncheckedIOException.class, () -> a.salvar(1L, new byte[]{1}));
        assertThrows(UncheckedIOException.class, () -> a.ler("1/nada"));

        Files.createDirectories(pasta.resolve("cheia/1/sub"));
        Files.writeString(pasta.resolve("cheia/1/sub/f"), "x");
        ArmazenamentoAnexos b = new ArmazenamentoAnexos(pasta.resolve("cheia").toString());
        assertThrows(UncheckedIOException.class, () -> b.apagar("1/sub")); // pasta não vazia
    }
}
