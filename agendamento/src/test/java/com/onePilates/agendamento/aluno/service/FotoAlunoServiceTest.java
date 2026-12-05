package com.onePilates.agendamento.aluno.service;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.imagem.service.ImagemService;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FotoAlunoServiceTest {

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};

    @Mock
    private AlunoRepository alunoRepository;
    @Mock
    private ImagemService imagemService;

    private FotoAlunoService service;
    private Aluno ana;

    @BeforeEach
    void setUp() {
        service = new FotoAlunoService(alunoRepository, imagemService);
        ana = Fixtures.aluno(1L, "Ana", "ana@teste.com");
    }

    @Test
    void troca_gravaNovaEApagaAntiga() {
        ana.setFoto("alunos/1/foto-velha.jpg");
        when(alunoRepository.findById(1L)).thenReturn(Optional.of(ana));
        MockMultipartFile f = new MockMultipartFile("arquivo", "x.jpg", "image/jpeg", PNG);
        when(imagemService.uploadFotoAluno(f, 1L, "png")).thenReturn("alunos/1/foto-nova.png");

        assertEquals("alunos/1/foto-nova.png", service.atualizar(1L, f));

        assertEquals("alunos/1/foto-nova.png", ana.getFoto());
        verify(alunoRepository).save(ana);
        verify(imagemService).removerObjeto("alunos/1/foto-velha.jpg");
    }

    @Test
    void alunoPeloEmail_semFotoAntiga() {
        when(alunoRepository.findByEmail("ana@teste.com")).thenReturn(Optional.of(ana));
        when(imagemService.uploadFotoAluno(any(), eq(1L), eq("png"))).thenReturn("alunos/1/f.png");

        service.atualizarPorEmail("ana@teste.com", new MockMultipartFile("arquivo", PNG));

        verify(imagemService, never()).removerObjeto(any());
    }

    @Test
    void recusaVazioGrandeEOQueNaoEFoto() throws IOException {
        when(alunoRepository.findById(1L)).thenReturn(Optional.of(ana));
        assertThrows(OperacaoInvalidaException.class, () -> service.atualizar(1L, null));
        assertThrows(OperacaoInvalidaException.class, () -> service.atualizar(1L, new MockMultipartFile("a", new byte[0])));
        assertThrows(OperacaoInvalidaException.class,
                () -> service.atualizar(1L, new MockMultipartFile("a", new byte[10 * 1024 * 1024 + 1])));
        assertThrows(OperacaoInvalidaException.class,
                () -> service.atualizar(1L, new MockMultipartFile("a", "%PDF-1.4".getBytes())));
        MultipartFile quebrado = mock(MultipartFile.class);
        when(quebrado.isEmpty()).thenReturn(false);
        when(quebrado.getSize()).thenReturn(5L);
        when(quebrado.getBytes()).thenThrow(new IOException("x"));
        assertThrows(OperacaoInvalidaException.class, () -> service.atualizar(1L, quebrado));
        verify(imagemService, never()).uploadFotoAluno(any(), any(), any());
    }

    @Test
    void remover_limpaCampoEArquivo_mesmoSeOArquivoFalhar() {
        ana.setFoto("alunos/1/f.png");
        when(alunoRepository.findByEmail("ana@teste.com")).thenReturn(Optional.of(ana));
        doThrow(new RuntimeException("disco")).when(imagemService).removerObjeto("alunos/1/f.png");

        service.removerPorEmail("ana@teste.com");

        assertNull(ana.getFoto());
        verify(alunoRepository).save(ana);
    }

    @Test
    void removerPorId_eApagarArquivoNaExclusao() {
        when(alunoRepository.findById(1L)).thenReturn(Optional.of(ana));
        service.remover(1L);
        verify(imagemService, never()).removerObjeto(any());

        ana.setFoto("alunos/1/g.png");
        service.apagarArquivo(ana);
        verify(imagemService).removerObjeto("alunos/1/g.png");
    }

    @Test
    void alunoInexistente() {
        when(alunoRepository.findById(9L)).thenReturn(Optional.empty());
        when(alunoRepository.findByEmail("x")).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.remover(9L));
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.removerPorEmail("x"));
    }
}
