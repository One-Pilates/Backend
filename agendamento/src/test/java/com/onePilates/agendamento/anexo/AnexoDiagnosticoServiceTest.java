package com.onePilates.agendamento.anexo;

import com.onePilates.agendamento.anexo.dto.AnexoDiagnosticoDTO;
import com.onePilates.agendamento.anexo.dto.ArquivoAnexo;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.evidencia.service.AcessoAlunoService;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.AnexoDiagnostico;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/** Anexos de saúde: acesso igual ao dos diagnósticos, só foto ou PDF de verdade, e limpeza do arquivo. */
@ExtendWith(MockitoExtension.class)
class AnexoDiagnosticoServiceTest {

    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2, 3};
    static final byte[] PDF = "%PDF-1.7 conteudo".getBytes(StandardCharsets.US_ASCII);

    @Mock
    private AnexoDiagnosticoRepository repository;
    @Mock
    private AlunoDiagnosticoRepository diagnosticoRepository;
    @Mock
    private AcessoAlunoService acesso;
    @Mock
    private ArmazenamentoAnexos armazenamento;

    private AnexoDiagnosticoService service;
    private Professor professora;

    @BeforeEach
    void setUp() {
        service = new AnexoDiagnosticoService(repository, diagnosticoRepository, acesso, armazenamento, 1, 3);
        professora = Fixtures.professor(5L, "Mariana");
    }

    private void diagnosticoExiste() {
        when(diagnosticoRepository.findByIdAndAlunoId(7L, 1L)).thenReturn(Optional.of(new AlunoDiagnostico()));
    }

    private AnexoDiagnostico anexo(Long id) {
        AnexoDiagnostico a = new AnexoDiagnostico();
        a.setId(id);
        a.setAlunoId(1L);
        a.setDiagnosticoId(7L);
        a.setNomeOriginal("raio-x.jpg");
        a.setTipoConteudo("image/jpeg");
        a.setTamanho(7L);
        a.setArquivo("1/uuid-" + id);
        a.setCriadoEm(LocalDateTime.now());
        a.setCriadoPor("Mariana");
        return a;
    }

    @Test
    void listar_confereAcessoEDiagnostico() {
        diagnosticoExiste();
        when(repository.findByAlunoIdAndDiagnosticoIdOrderByCriadoEmDesc(1L, 7L)).thenReturn(List.of(anexo(2L)));

        List<AnexoDiagnosticoDTO> lista = service.listar(1L, 7L, professora);

        verify(acesso).exigirAcesso(professora, 1L, true);
        assertEquals(1, lista.size());
        assertEquals("raio-x.jpg", lista.get(0).nome());
        assertEquals("Mariana", lista.get(0).criadoPor());
    }

    @Test
    void listar_diagnosticoDeOutroAluno_naoEncontrado() {
        when(diagnosticoRepository.findByIdAndAlunoId(7L, 1L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.listar(1L, 7L, professora));
        verifyNoInteractions(repository);
    }

    @Test
    void semAcessoAoAluno_naoLeNada() {
        when(acesso.exigirAcesso(professora, 1L, true)).thenThrow(new AccessDeniedException("não"));
        assertThrows(AccessDeniedException.class, () -> service.baixar(1L, 7L, 2L, professora));
        verifyNoInteractions(repository, armazenamento);
    }

    @Test
    void enviar_fotoGravaNaPastaPrivadaComTipoReal() {
        diagnosticoExiste();
        when(armazenamento.salvar(1L, JPEG)).thenReturn("1/abc");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));
        // o celular diz que é PDF e manda um caminho no nome; vale o conteúdo, e o nome perde o caminho
        MockMultipartFile f = new MockMultipartFile("arquivo", "../../etc/Exame <1>.pdf", "application/pdf", JPEG);

        AnexoDiagnosticoDTO dto = service.enviar(1L, 7L, f, professora);

        ArgumentCaptor<AnexoDiagnostico> cap = ArgumentCaptor.forClass(AnexoDiagnostico.class);
        verify(repository).save(cap.capture());
        assertEquals("1/abc", cap.getValue().getArquivo());
        assertEquals("image/jpeg", dto.tipo());
        assertEquals("Exame 1.jpg", dto.nome());
        assertEquals(7L, dto.tamanho());
        assertEquals("Mariana", dto.criadoPor());
    }

    @Test
    void enviar_pdfSemUsuario() {
        diagnosticoExiste();
        when(armazenamento.salvar(anyLong(), any())).thenReturn("1/x");
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        AnexoDiagnosticoDTO dto = service.enviar(1L, 7L, new MockMultipartFile("arquivo", null, null, PDF), null);

        assertEquals("application/pdf", dto.tipo());
        assertEquals("anexo.pdf", dto.nome());
        assertNull(dto.criadoPor());
    }

    @Test
    void enviar_vazioOuNulo_recusa() {
        diagnosticoExiste();
        assertThrows(OperacaoInvalidaException.class, () -> service.enviar(1L, 7L, null, professora));
        assertThrows(OperacaoInvalidaException.class,
                () -> service.enviar(1L, 7L, new MockMultipartFile("arquivo", new byte[0]), professora));
        verifyNoInteractions(armazenamento);
    }

    @Test
    void enviar_acimaDoLimite_recusa() {
        diagnosticoExiste();
        byte[] grande = new byte[1024 * 1024 + 1];
        OperacaoInvalidaException e = assertThrows(OperacaoInvalidaException.class,
                () -> service.enviar(1L, 7L, new MockMultipartFile("arquivo", grande), professora));
        assertTrue(e.getMessage().contains("1 MB"));
    }

    @Test
    void enviar_limiteDeAnexosPorDiagnostico() {
        diagnosticoExiste();
        when(repository.countByDiagnosticoId(7L)).thenReturn(3L);
        assertThrows(OperacaoInvalidaException.class,
                () -> service.enviar(1L, 7L, new MockMultipartFile("arquivo", JPEG), professora));
    }

    @Test
    void enviar_tipoNaoAceito_recusa() {
        diagnosticoExiste();
        MockMultipartFile html = new MockMultipartFile("arquivo", "x.jpg", "image/jpeg", "<html>".getBytes());
        assertThrows(OperacaoInvalidaException.class, () -> service.enviar(1L, 7L, html, professora));
        verifyNoInteractions(armazenamento);
    }

    @Test
    void enviar_falhaAoLerArquivo() throws IOException {
        diagnosticoExiste();
        MultipartFile f = mock(MultipartFile.class);
        when(f.isEmpty()).thenReturn(false);
        when(f.getSize()).thenReturn(10L);
        when(f.getBytes()).thenThrow(new IOException("x"));
        assertThrows(UncheckedIOException.class, () -> service.enviar(1L, 7L, f, professora));
    }

    @Test
    void baixar_devolveConteudo() {
        diagnosticoExiste();
        when(repository.findByIdAndAlunoIdAndDiagnosticoId(2L, 1L, 7L)).thenReturn(Optional.of(anexo(2L)));
        when(armazenamento.ler("1/uuid-2")).thenReturn(JPEG);

        ArquivoAnexo a = service.baixar(1L, 7L, 2L, professora);

        assertEquals("raio-x.jpg", a.nome());
        assertEquals("image/jpeg", a.tipo());
        assertArrayEquals(JPEG, a.conteudo());
    }

    @Test
    void baixar_anexoDeOutroDiagnostico_naoEncontrado() {
        diagnosticoExiste();
        when(repository.findByIdAndAlunoIdAndDiagnosticoId(2L, 1L, 7L)).thenReturn(Optional.empty());
        assertThrows(EntidadeNaoEncontradaException.class, () -> service.baixar(1L, 7L, 2L, professora));
    }

    @Test
    void excluir_apagaRegistroEArquivo() {
        diagnosticoExiste();
        AnexoDiagnostico a = anexo(2L);
        when(repository.findByIdAndAlunoIdAndDiagnosticoId(2L, 1L, 7L)).thenReturn(Optional.of(a));

        service.excluir(1L, 7L, 2L, professora);

        verify(repository).delete(a);
        verify(armazenamento).apagar("1/uuid-2");
    }

    @Test
    void removerDoDiagnosticoEDoAluno_apagaArquivos() {
        when(repository.findByDiagnosticoId(7L)).thenReturn(List.of(anexo(2L), anexo(3L)));
        when(repository.findByAlunoId(1L)).thenReturn(List.of());

        service.removerDoDiagnostico(7L);
        service.removerDoAluno(1L);

        verify(armazenamento).apagar("1/uuid-2");
        verify(armazenamento).apagar("1/uuid-3");
        verify(repository, times(1)).deleteAll(any());
    }

    @Test
    void tipoReal_reconheceAssinaturas() {
        assertEquals("image/png", AnexoDiagnosticoService.tipoReal(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10}));
        assertEquals("image/webp", AnexoDiagnosticoService.tipoReal("RIFF0000WEBPVP8 ".getBytes()));
        assertEquals("image/heic", AnexoDiagnosticoService.tipoReal("0000ftypheic0000".getBytes()));
        assertEquals("image/heic", AnexoDiagnosticoService.tipoReal("0000ftypmif10000".getBytes()));
        assertNull(AnexoDiagnosticoService.tipoReal("0000ftypmp42".getBytes()));
        assertNull(AnexoDiagnosticoService.tipoReal("RIFF0000WAVE".getBytes()));
        assertNull(AnexoDiagnosticoService.tipoReal(new byte[]{1}));
    }

    @Test
    void nomeSeguro_cortaNomesLongos() {
        String nome = AnexoDiagnosticoService.nomeSeguro("a".repeat(300) + ".png", "image/png");
        assertEquals(154, nome.length());
        assertEquals("anexo.pdf", AnexoDiagnosticoService.nomeSeguro("C:\\docs\\.pdf", "application/pdf"));
        assertEquals("laudo.pdf", AnexoDiagnosticoService.nomeSeguro("laudo", "application/pdf"));
    }
}
