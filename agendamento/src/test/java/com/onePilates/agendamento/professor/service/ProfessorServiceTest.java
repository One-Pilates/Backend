package com.onePilates.agendamento.professor.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.agendamento.service.AgendamentoService;
import com.onePilates.agendamento.dashboard.dto.RespostaDashProfessoraDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.endereco.dto.EnderecoDTO;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.exception.CampoObrigatorioException;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.imagem.service.ImagemService;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Endereco;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.DiaSemana;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.professor.dto.ProfessorDTO;
import com.onePilates.agendamento.professor.dto.ProfessorPaginadoResponseDTO;
import com.onePilates.agendamento.professor.dto.ProfessorResponseDTO;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ProfessorServiceTest {

    private final ProfessorRepository professorRepository = mock(ProfessorRepository.class);
    private final EspecialidadeRepository especialidadeRepository = mock(EspecialidadeRepository.class);
    private final AgendamentoRepository agendamentoRepository = mock(AgendamentoRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final ImagemService imagemService = mock(ImagemService.class);
    private final RabbitMQProducer rabbit = mock(RabbitMQProducer.class);
    private final ProfessorService service = new ProfessorService(professorRepository, especialidadeRepository,
            agendamentoRepository, mock(AgendamentoService.class), passwordEncoder, imagemService, rabbit);

    private ProfessorDTO dto;
    private Especialidade pilates;

    @BeforeEach
    void setUp() {
        pilates = new Especialidade();
        pilates.setId(1L);
        pilates.setNome("Pilates");
        dto = new ProfessorDTO();
        dto.setNome("Ana");
        dto.setEmail("ana@one.com");
        dto.setCpf("11144477735");
        dto.setIdade(LocalDate.of(1990, 1, 1));
        dto.setSenha("segredo1");
        dto.setCargo("Professora");
        dto.setTelefone("11999999999");
        dto.setEspecialidadeIds(Set.of(1L));
        EnderecoDTO e = new EnderecoDTO();
        e.setRua("Rua A");
        e.setNumero("1");
        e.setBairro("Centro");
        e.setCidade("SP");
        e.setEstado("SP");
        e.setCep("01000000");
        e.setUf("SP");
        dto.setEndereco(e);
        when(especialidadeRepository.findById(1L)).thenReturn(Optional.of(pilates));
        when(passwordEncoder.encode(any())).thenReturn("hash");
        when(professorRepository.save(any(Professor.class))).thenAnswer(inv -> {
            Professor p = inv.getArgument(0);
            if (p.getId() == null) p.setId(7L);
            return p;
        });
    }

    private Professor professor(Long id) {
        Professor p = new Professor();
        p.setId(id);
        p.setNome("Ana");
        p.setRole(Role.PROFESSOR);
        return p;
    }

    @Test
    void criaProfessorComEnderecoEspecialidadeEEmail() {
        ProfessorResponseDTO r = service.criarProfessor(dto);
        assertThat(r.getId()).isEqualTo(7L);
        assertThat(r.getRole()).isEqualTo("PROFESSOR");
        assertThat(r.getEndereco().getRua()).isEqualTo("Rua A");
        assertThat(r.getEspecialidades()).extracting("nome").containsExactly("Pilates");
        verify(rabbit).enviarPraFilaDeEmails(any());
    }

    @Test
    void criaComImagemEnviada() throws Exception {
        dto.setImagem(new MockMultipartFile("f", "a.png", "image/png", new byte[]{1}));
        when(imagemService.uploadFotoPerfil(any(), eq(7L))).thenReturn("professores/7/a.png");
        assertThat(service.criarProfessor(dto).getFoto()).isEqualTo("professores/7/a.png");
    }

    @Test
    void falhaNoUploadNaoImpedeCriacao() throws Exception {
        dto.setImagem(new MockMultipartFile("f", "a.png", "image/png", new byte[]{1}));
        when(imagemService.uploadFotoPerfil(any(), anyLong())).thenThrow(new RuntimeException("disco"));
        assertThat(service.criarProfessor(dto).getFoto()).isNull();
    }

    @Test
    void criaComFotoEmTexto() {
        dto.setFoto("x.png");
        dto.setRole(Role.ADMINISTRADOR);
        ProfessorResponseDTO r = service.criarProfessor(dto);
        assertThat(r.getFoto()).isEqualTo("x.png");
        assertThat(r.getRole()).isEqualTo("ADMINISTRADOR");
    }

    @Test
    void rejeitaRoleAlunoECamposObrigatorios() {
        dto.setRole(Role.ALUNO);
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(OperacaoInvalidaException.class);
        dto.setRole(null);
        dto.setNome(" ");
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(CampoObrigatorioException.class);
        dto.setNome("Ana");
        dto.setEmail(null);
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(CampoObrigatorioException.class);
        dto.setEmail("a@a.com");
        dto.setSenha("");
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(CampoObrigatorioException.class);
    }

    @Test
    void especialidadeInexistente() {
        dto.setEspecialidadeIds(Set.of(99L));
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void erroInesperadoNaCriacaoEhRepassado() {
        when(professorRepository.save(any())).thenThrow(new IllegalStateException("db"));
        assertThatThrownBy(() -> service.criarProfessor(dto)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listagens() {
        Professor p = professor(1L);
        p.setEspecialidades(Set.of(pilates));
        when(professorRepository.findAll()).thenReturn(List.of(p));
        when(professorRepository.findAll(any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(p)));
        when(professorRepository.findByNomeContainingIgnoreCase(eq("an"), any())).thenReturn(new PageImpl<>(List.of(p)));
        when(professorRepository.findById(1L)).thenReturn(Optional.of(p));

        assertThat(service.listarTodosDTO()).hasSize(1);
        ProfessorPaginadoResponseDTO pag = service.listarTodosPaginadosDTO(PageRequest.of(0, 10), null);
        assertThat(pag.getTotalRegistros()).isEqualTo(1);
        assertThat(service.listarTodosPaginadosDTO(PageRequest.of(0, 10), "an").getProfessores()).hasSize(1);
        assertThat(service.buscarPorIdDTO(1L).getNome()).isEqualTo("Ana");
        assertThatThrownBy(() -> service.buscarPorIdDTO(2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void atualizaTodosOsCampos() {
        Professor p = professor(1L);
        when(professorRepository.findById(1L)).thenReturn(Optional.of(p));
        dto.setFoto("f.png");
        dto.setObservacoes("obs");
        dto.setNotificacaoAtiva(true);
        dto.setStatus(false);
        dto.setRole(Role.SECRETARIA);
        ProfessorResponseDTO r = service.atualizarProfessor(1L, dto);
        assertThat(r.getEmail()).isEqualTo("ana@one.com");
        assertThat(r.getRole()).isEqualTo("SECRETARIA");
        assertThat(r.getEndereco().getCep()).isEqualTo("01000000");
        assertThat(r.getStatus()).isFalse();

        // endereço existente é mantido e só os campos enviados mudam
        ProfessorDTO parcial = new ProfessorDTO();
        EnderecoDTO e = new EnderecoDTO();
        e.setRua("Rua B");
        parcial.setEndereco(e);
        assertThat(service.atualizarProfessor(1L, parcial).getEndereco().getBairro()).isEqualTo("Centro");
    }

    @Test
    void atualizacaoRejeitaAlunoEEspecialidadeInexistente() {
        when(professorRepository.findById(1L)).thenReturn(Optional.of(professor(1L)));
        ProfessorDTO d = new ProfessorDTO();
        d.setRole(Role.ALUNO);
        assertThatThrownBy(() -> service.atualizarProfessor(1L, d)).isInstanceOf(OperacaoInvalidaException.class);
        ProfessorDTO d2 = new ProfessorDTO();
        d2.setEspecialidadeIds(Set.of(5L));
        assertThatThrownBy(() -> service.atualizarProfessor(1L, d2)).isInstanceOf(EntidadeNaoEncontradaException.class);
        when(professorRepository.save(any())).thenThrow(new IllegalStateException("db"));
        assertThatThrownBy(() -> service.atualizarProfessor(1L, new ProfessorDTO())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void excluiComAgendamentosEFoto() {
        Professor p = professor(1L);
        p.setFoto("f.png");
        when(professorRepository.findById(1L)).thenReturn(Optional.of(p));
        when(agendamentoRepository.findByProfessorId(1L)).thenReturn(List.of(new Agendamento()));
        service.excluirProfessor(1L);
        verify(agendamentoRepository).deleteAll(any());
        verify(imagemService).removerObjeto("f.png");
        verify(professorRepository).deleteById(1L);
    }

    @Test
    void excluiSemAgendamentosEErros() {
        when(professorRepository.findById(1L)).thenReturn(Optional.of(professor(1L)));
        when(agendamentoRepository.findByProfessorId(1L)).thenReturn(List.of());
        service.excluirProfessor(1L);
        verify(agendamentoRepository, never()).deleteAll(any());
        assertThatThrownBy(() -> service.excluirProfessor(2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
        doThrow(new IllegalStateException("db")).when(professorRepository).deleteById(1L);
        assertThatThrownBy(() -> service.excluirProfessor(1L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void salvaFotoERemoveAnterior() throws Exception {
        Professor p = professor(1L);
        p.setFoto("velha.png");
        when(professorRepository.findById(1L)).thenReturn(Optional.of(p));
        when(imagemService.uploadFotoPerfil(any(), eq(1L))).thenReturn("nova.png");
        assertThat(service.salvarFoto(1L, new MockMultipartFile("f", new byte[]{1}))).isEqualTo("nova.png");
        verify(imagemService).removerObjeto("velha.png");

        when(imagemService.uploadFotoPerfil(any(), eq(1L))).thenThrow(new RuntimeException("x"));
        assertThatThrownBy(() -> service.salvarFoto(1L, null)).isInstanceOf(RuntimeException.class)
                .hasMessage("Erro ao salvar foto");
        assertThatThrownBy(() -> service.salvarFoto(9L, null)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void dashboardDeProfessorInexistenteOuSemAulas() {
        assertThatThrownBy(() -> service.respostaDashProfessora(1L, 30)).isInstanceOf(EntidadeNaoEncontradaException.class);
        when(professorRepository.existsById(1L)).thenReturn(true);
        when(agendamentoRepository.countByProfessorIdAndPeriod(eq(1L), any(), any())).thenReturn(0L);
        RespostaDashProfessoraDTO r = service.respostaDashProfessora(1L, 30);
        assertThat(r.getAgendamentosPorDiasDTO()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"monday,SEGUNDA", "tuesday,TERCA", "wednesday,QUARTA", "thursday,QUINTA",
            "friday,SEXTA", "saturday,SABADO", "sunday,DOMINGO"})
    void dashboardCalculaKpis(String dia, DiaSemana esperado) {
        when(professorRepository.existsById(1L)).thenReturn(true);
        when(agendamentoRepository.countByProfessorIdAndPeriod(eq(1L), any(), any())).thenReturn(3L);
        List<Object[]> porDia = new ArrayList<>();
        porDia.add(new Object[]{dia, 3L});
        porDia.add(new Object[]{null, 1L});
        when(agendamentoRepository.buscarAgendamentosPorDiaSemanaRaw(eq(1L), any(), any())).thenReturn(porDia);
        List<Object[]> porEsp = new ArrayList<>();
        porEsp.add(new Object[]{"Pilates", 100.0});
        porEsp.add(new Object[]{null, null});
        when(agendamentoRepository.buscarDistribuicaoAulasPorEspecialidadeRaw(eq(1L), any(), any(), eq(3L))).thenReturn(porEsp);

        Aluno a1 = new Aluno();
        a1.setId(1L);
        AgendamentoAluno v1 = new AgendamentoAluno();
        v1.setAluno(a1);
        AgendamentoAluno v2 = new AgendamentoAluno();
        v2.setAluno(a1);
        Agendamento ag = new Agendamento();
        ag.setEspecialidade(pilates);
        ag.setAgendamentoAlunos(Set.of(v1, v2));
        Agendamento semNada = new Agendamento();
        when(agendamentoRepository.findAgendamentosByProfessorAndPeriod(eq(1L), any(), any())).thenReturn(List.of(ag, semNada));

        RespostaDashProfessoraDTO r = service.respostaDashProfessora(1L, 30);
        assertThat(r.getAgendamentosPorDiasDTO()).hasSize(1);
        assertThat(r.getAulasPorEspecialidadesDTO()).hasSize(1);
        assertThat(r.getKpisProfessorDTO().getDiaSemanaComMaiorAtendimento()).isEqualTo(esperado);
        assertThat(r.getKpisProfessorDTO().getQtdAlunosAtendidos()).isEqualTo(1);
        assertThat(r.getKpisProfessorDTO().getEspecialidadeMaisRequisitada()).isEqualTo("Pilates");
        assertThat(r.getKpisProfessorDTO().getQtdTotalSessoesRealizadas()).isEqualTo(2);
    }

    @Test
    void toResponseSemEnderecoNemEspecialidades() {
        Professor p = professor(3L);
        p.setRole(null);
        ProfessorResponseDTO r = service.toResponseDTO(p);
        assertThat(r.getRole()).isNull();
        assertThat(r.getEndereco()).isNull();
        p.setEndereco(new Endereco());
        assertThat(service.toResponseDTO(p).getEndereco()).isNotNull();
    }
}
