package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.evidencia.dto.DiagnosticoRequestDTO;
import com.onePilates.agendamento.evidencia.dto.DiagnosticoResponseDTO;
import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.EvidenciaSalvaResponseDTO;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.evidencia.repository.AlunoEvidenciaSalvaRepository;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.AlunoEvidenciaSalva;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.OrigemDiagnostico;
import com.onePilates.agendamento.model.enums.RegiaoCorporal;
import com.onePilates.agendamento.testsupport.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Diagnósticos e evidências salvas na ficha do aluno: regras de cada operação e o acesso exigido. */
@ExtendWith(MockitoExtension.class)
class SaudeAlunoServicesTest {

    @Mock
    private AlunoDiagnosticoRepository diagnosticoRepository;
    @Mock
    private AlunoEvidenciaSalvaRepository evidenciaRepository;
    @Mock
    private AcessoAlunoService acesso;
    @Mock
    private com.onePilates.agendamento.anexo.AnexoDiagnosticoService anexos;

    private DiagnosticoService diagnosticos;
    private EvidenciaSalvaService evidencias;
    private Aluno ana;
    private Professor professora;

    @BeforeEach
    void setUp() {
        diagnosticos = new DiagnosticoService(diagnosticoRepository, acesso, anexos);
        evidencias = new EvidenciaSalvaService(evidenciaRepository, acesso);
        ana = Fixtures.aluno(1L, "Ana", "ana@teste.com");
        professora = Fixtures.professor(5L, "Mariana");
    }

    private AlunoDiagnostico diagnostico(Long id, boolean ativo) {
        AlunoDiagnostico d = new AlunoDiagnostico();
        d.setId(id);
        d.setAluno(ana);
        d.setCondicao("Lombalgia");
        d.setAtivo(ativo);
        d.setDataRegistro(LocalDateTime.now().minusDays(10));
        return d;
    }

    // ---------- diagnósticos ----------

    @Test
    void listarDiagnosticos_exigeAcessoComSecretariaEMapeia() {
        AlunoDiagnostico d = diagnostico(3L, true);
        d.setRegistradoPor(professora);
        when(diagnosticoRepository.findByAlunoIdOrderByAtivoDescDataRegistroDesc(1L))
                .thenReturn(List.of(d, diagnostico(4L, false)));

        List<DiagnosticoResponseDTO> lista = diagnosticos.listar(1L, professora);

        verify(acesso).exigirAcesso(professora, 1L, true);
        assertEquals(2, lista.size());
        assertEquals("Mariana", lista.get(0).registradoPor());
        assertNull(lista.get(1).registradoPor());
        assertEquals(1L, lista.get(0).alunoId());
    }

    @Test
    void criarDiagnostico_limpaTextoEFicaAtivoPorPadrao() {
        when(acesso.exigirAcesso(professora, 1L, true)).thenReturn(ana);
        when(diagnosticoRepository.save(any(AlunoDiagnostico.class))).thenAnswer(inv -> inv.getArgument(0));

        DiagnosticoResponseDTO r = diagnosticos.criar(1L, new DiagnosticoRequestDTO(
                "  Hérnia de disco  ", RegiaoCorporal.COLUNA_CERVICAL, "   ", OrigemDiagnostico.LAUDO_MEDICO, null), professora);

        assertEquals("Hérnia de disco", r.condicao());
        assertNull(r.descricao());
        assertTrue(r.ativo());
        assertEquals(RegiaoCorporal.COLUNA_CERVICAL, r.regiaoCorporal());
        assertEquals(OrigemDiagnostico.LAUDO_MEDICO, r.origem());
        assertEquals("Mariana", r.registradoPor());
        assertNotNull(r.dataRegistro());
    }

    @Test
    void criarDiagnostico_respeitaAtivoFalsoEDescricao() {
        when(acesso.exigirAcesso(professora, 1L, true)).thenReturn(ana);
        when(diagnosticoRepository.save(any(AlunoDiagnostico.class))).thenAnswer(inv -> inv.getArgument(0));

        DiagnosticoResponseDTO r = diagnosticos.criar(1L, new DiagnosticoRequestDTO(
                "Tendinite", null, "  Ombro direito ", OrigemDiagnostico.AUTODECLARADO, false), professora);

        assertFalse(r.ativo());
        assertEquals("Ombro direito", r.descricao());
    }

    @Test
    void atualizarDiagnostico_mudaCamposEAtivoQuandoInformado() {
        AlunoDiagnostico d = diagnostico(3L, true);
        when(diagnosticoRepository.findByIdAndAlunoId(3L, 1L)).thenReturn(Optional.of(d));
        when(diagnosticoRepository.save(d)).thenReturn(d);

        DiagnosticoResponseDTO r = diagnosticos.atualizar(1L, 3L, new DiagnosticoRequestDTO(
                "Lombalgia crônica", null, null, null, false), professora);

        verify(acesso).exigirAcesso(professora, 1L, true);
        assertEquals("Lombalgia crônica", r.condicao());
        assertFalse(r.ativo());
        assertNotNull(r.dataAtualizacao());
    }

    @Test
    void atualizarDiagnostico_semAtivoMantemOValor() {
        AlunoDiagnostico d = diagnostico(3L, false);
        when(diagnosticoRepository.findByIdAndAlunoId(3L, 1L)).thenReturn(Optional.of(d));
        when(diagnosticoRepository.save(d)).thenReturn(d);

        DiagnosticoResponseDTO r = diagnosticos.atualizar(1L, 3L,
                new DiagnosticoRequestDTO("Lombalgia", null, null, null, null), professora);

        assertFalse(r.ativo());
    }

    @Test
    void atualizarOuExcluirDiagnosticoDeOutroAlunoNaoEncontra() {
        when(diagnosticoRepository.findByIdAndAlunoId(9L, 1L)).thenReturn(Optional.empty());

        assertThrows(EntidadeNaoEncontradaException.class, () -> diagnosticos.atualizar(1L, 9L,
                new DiagnosticoRequestDTO("X", null, null, null, null), professora));
        assertThrows(EntidadeNaoEncontradaException.class, () -> diagnosticos.excluir(1L, 9L, professora));
        verify(diagnosticoRepository, never()).delete(any());
    }

    @Test
    void excluirDiagnostico_apaga() {
        AlunoDiagnostico d = diagnostico(3L, true);
        when(diagnosticoRepository.findByIdAndAlunoId(3L, 1L)).thenReturn(Optional.of(d));

        diagnosticos.excluir(1L, 3L, professora);

        verify(acesso).exigirAcesso(professora, 1L, true);
        verify(anexos).removerDoDiagnostico(3L);
        verify(diagnosticoRepository).delete(d);
    }

    // ---------- evidências salvas ----------

    private AlunoEvidenciaSalva evidencia(Long id) {
        AlunoEvidenciaSalva e = new AlunoEvidenciaSalva();
        e.setId(id);
        e.setAluno(ana);
        e.setTitulo("Pilates na lombalgia");
        e.setLink("https://pubmed.ncbi.nlm.nih.gov/123/");
        e.setSalvoEm(LocalDateTime.now());
        return e;
    }

    @Test
    void listarEvidencias_semSecretariaEMapeia() {
        AlunoEvidenciaSalva comAutor = evidencia(1L);
        comAutor.setSalvoPor(professora);
        when(evidenciaRepository.findByAlunoIdOrderBySalvoEmDesc(1L)).thenReturn(List.of(comAutor, evidencia(2L)));

        List<EvidenciaSalvaResponseDTO> lista = evidencias.listar(1L, professora);

        verify(acesso).exigirAcesso(professora, 1L, false);
        assertEquals("Mariana", lista.get(0).salvoPor());
        assertNull(lista.get(1).salvoPor());
    }

    @Test
    void salvarEvidencia_guardaComAutorEDataSemEspacos() {
        when(acesso.exigirAcesso(professora, 1L, false)).thenReturn(ana);
        when(evidenciaRepository.existsByAlunoIdAndLink(1L, " https://pubmed.ncbi.nlm.nih.gov/123/ ")).thenReturn(false);
        when(evidenciaRepository.save(any(AlunoEvidenciaSalva.class))).thenAnswer(inv -> inv.getArgument(0));

        EvidenciaSalvaResponseDTO r = evidencias.salvar(1L, new EvidenciaSalvaRequestDTO(
                " Pilates na lombalgia ", " https://pubmed.ncbi.nlm.nih.gov/123/ ", "resultado do ensaio", 2021,
                "Bom para a Ana"), professora);

        assertEquals("Pilates na lombalgia", r.titulo());
        assertEquals("https://pubmed.ncbi.nlm.nih.gov/123/", r.link());
        assertEquals(2021, r.ano());
        assertEquals("resultado do ensaio", r.tipoReferencia());
        assertEquals("Bom para a Ana", r.nota());
        assertEquals("Mariana", r.salvoPor());
        assertNotNull(r.salvoEm());
    }

    @Test
    void salvarEvidenciaRepetidaNaoPode() {
        when(acesso.exigirAcesso(professora, 1L, false)).thenReturn(ana);
        when(evidenciaRepository.existsByAlunoIdAndLink(1L, "https://clinicaltrials.gov/study/NCT1")).thenReturn(true);

        assertThrows(OperacaoInvalidaException.class, () -> evidencias.salvar(1L, new EvidenciaSalvaRequestDTO(
                "Estudo", "https://clinicaltrials.gov/study/NCT1", null, null, null), professora));
        verify(evidenciaRepository, never()).save(any());
    }

    @Test
    void removerEvidencia_apagaOuNaoEncontra() {
        AlunoEvidenciaSalva e = evidencia(4L);
        when(evidenciaRepository.findByIdAndAlunoId(4L, 1L)).thenReturn(Optional.of(e));
        when(evidenciaRepository.findByIdAndAlunoId(5L, 1L)).thenReturn(Optional.empty());

        evidencias.remover(1L, 4L, professora);
        verify(evidenciaRepository).delete(e);

        assertThrows(EntidadeNaoEncontradaException.class, () -> evidencias.remover(1L, 5L, professora));
    }
}
