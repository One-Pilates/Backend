package com.onePilates.agendamento.evidencia.service;

import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.evidencia.dto.EstudoEvidenciaDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaRequestDTO;
import com.onePilates.agendamento.evidencia.dto.PesquisaEvidenciaResponseDTO;
import com.onePilates.agendamento.evidencia.dto.StatusPesquisaEvidencia;
import com.onePilates.agendamento.evidencia.dto.SugestaoExercicioDTO;
import com.onePilates.agendamento.evidencia.dto.TemaClinicoDTO;
import com.onePilates.agendamento.evidencia.repository.AlunoDiagnosticoRepository;
import com.onePilates.agendamento.evidencia.repository.PesquisaEvidenciaRepository;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.AlunoDiagnostico;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.PesquisaEvidencia;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.RegiaoCorporal;
import com.onePilates.agendamento.model.enums.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EvidenciaServiceTest {

    private final AcessoAlunoService acesso = mock(AcessoAlunoService.class);
    private final AlunoDiagnosticoRepository diagnosticos = mock(AlunoDiagnosticoRepository.class);
    private final PesquisaEvidenciaRepository pesquisas = mock(PesquisaEvidenciaRepository.class);
    private final EspecialidadeRepository especialidades = mock(EspecialidadeRepository.class);
    private final ExtratorTemaClinico extrator = mock(ExtratorTemaClinico.class);
    private final EstudosEtlRepository estudosRepo = mock(EstudosEtlRepository.class);
    private final RedatorEvidencias redator = mock(RedatorEvidencias.class);
    private final EvidenciaService service = new EvidenciaService(acesso, diagnosticos, pesquisas, especialidades,
            extrator, estudosRepo, redator);

    private Funcionario professor;
    private Aluno aluno;
    private final List<EstudoEvidenciaDTO> estudos = List.of(
            new EstudoEvidenciaDTO(1, "Pilates LBP", null, "PubMed", 2021, "r", "https://pubmed.ncbi.nlm.nih.gov/1/"));

    @BeforeEach
    void setUp() {
        professor = new Professor();
        professor.setId(3L);
        professor.setRole(Role.PROFESSOR);
        aluno = new Aluno();
        aluno.setId(10L);
        aluno.setNome("Maria Souza");
        aluno.setDataNascimento(LocalDate.now().minusYears(40).minusDays(1));
        AlunoDiagnostico d = new AlunoDiagnostico();
        d.setCondicao("Hérnia de disco");
        d.setRegiaoCorporal(RegiaoCorporal.COLUNA_LOMBAR);
        d.setDescricao("Maria sente dor ao flexionar");
        when(acesso.exigirAcesso(professor, 10L, false)).thenReturn(aluno);
        when(diagnosticos.findByAlunoIdAndAtivoTrueOrderByDataRegistroDesc(10L)).thenReturn(List.of(d));
    }

    @Test
    void pesquisaComDiagnosticoDoAlunoSemMandarONome() {
        when(extrator.extrair(anyString())).thenReturn(new TemaClinicoDTO("disc herniation", null, false, false));
        when(estudosRepo.buscar(eq("disc herniation"), eq("pilates"), eq(40), eq(5))).thenReturn(estudos);
        when(redator.redigir(anyString(), isNull(), eq(estudos), eq(false))).thenReturn(new RedatorEvidencias.Redacao(
                "resumo", List.of(new SugestaoExercicioDTO("Ponte", "d", "c", 1))));

        PesquisaEvidenciaResponseDTO r = service.pesquisar(
                new PesquisaEvidenciaRequestDTO(10L, null, null, List.of("Pilates", "inválido"), null, null), professor);

        assertThat(r.status()).isEqualTo(StatusPesquisaEvidencia.OK);
        assertThat(r.estudos()).hasSize(1);
        assertThat(r.sugestoesExercicios()).hasSize(1);
        assertThat(r.aviso()).isEqualTo(EvidenciaService.AVISO);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(extrator).extrair(texto.capture());
        assertThat(texto.getValue()).contains("Hérnia de disco", "coluna lombar", "[aluno] sente dor").doesNotContain("Maria");
        verify(pesquisas).save(any(PesquisaEvidencia.class));
    }

    @Test
    void semTermoClinicoNaoChamaABase() {
        when(extrator.extrair(anyString())).thenReturn(TemaClinicoDTO.semTermo());
        PesquisaEvidenciaResponseDTO r = service.pesquisar(
                new PesquisaEvidenciaRequestDTO(null, null, "quero ideias", null, null, null), professor);
        assertThat(r.status()).isEqualTo(StatusPesquisaEvidencia.SEM_TERMO_CLINICO);
        verify(estudosRepo, never()).buscar(any(), any(), any(), anyInt());
        verify(pesquisas).save(any(PesquisaEvidencia.class));
    }

    @Test
    void urgenciaRemoveSugestoes() {
        when(extrator.extrair(anyString())).thenReturn(new TemaClinicoDTO("low back pain", null, true, false));
        when(estudosRepo.buscar(any(), any(), any(), anyInt())).thenReturn(estudos);
        when(redator.redigir(anyString(), any(), any(), anyBoolean())).thenReturn(new RedatorEvidencias.Redacao(
                "procure avaliação", List.of(new SugestaoExercicioDTO("Ponte", "d", "c", null))));
        PesquisaEvidenciaResponseDTO r = service.pesquisar(
                new PesquisaEvidenciaRequestDTO(null, null, "dor lombar após queda recente", null, null, null), professor);
        assertThat(r.status()).isEqualTo(StatusPesquisaEvidencia.URGENCIA);
        assertThat(r.sugestoesExercicios()).isEmpty();
    }

    @Test
    void semResultados() {
        when(extrator.extrair(anyString())).thenReturn(new TemaClinicoDTO("rare thing", null, false, false));
        when(estudosRepo.buscar(any(), any(), any(), anyInt())).thenReturn(List.of());
        when(redator.redigir(anyString(), any(), any(), anyBoolean())).thenReturn(new RedatorEvidencias.Redacao(null, List.of()));
        PesquisaEvidenciaResponseDTO r = service.pesquisar(
                new PesquisaEvidenciaRequestDTO(null, null, "algo raro", null, null, 3), professor);
        assertThat(r.status()).isEqualTo(StatusPesquisaEvidencia.SEM_RESULTADOS);
    }

    @Test
    void secretariaNaoPesquisa() {
        Funcionario sec = new Professor();
        sec.setRole(Role.SECRETARIA);
        assertThatThrownBy(() -> service.pesquisar(
                new PesquisaEvidenciaRequestDTO(null, null, "dor", null, null, null), sec))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void semTextoEDiagnosticoFalha() {
        when(diagnosticos.findByAlunoIdAndAtivoTrueOrderByDataRegistroDesc(10L)).thenReturn(List.of());
        assertThatThrownBy(() -> service.pesquisar(
                new PesquisaEvidenciaRequestDTO(10L, null, null, null, null, null), professor))
                .isInstanceOf(OperacaoInvalidaException.class);
    }
}
