package com.onePilates.agendamento.secretaria.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.dashboard.dto.ResponsDashSecretariaAdmDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.endereco.dto.EnderecoDTO;
import com.onePilates.agendamento.endereco.repository.EnderecoRepository;
import com.onePilates.agendamento.exception.CpfJaCadastradoException;
import com.onePilates.agendamento.exception.EmailJaCadastradoException;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.imagem.service.ImagemService;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.AgendamentoAluno;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Endereco;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Secretaria;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.secretaria.dto.SecretariaDTO;
import com.onePilates.agendamento.secretaria.dto.SecretariaResponseDTO;
import com.onePilates.agendamento.secretaria.repository.SecretariaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

class SecretariaServiceTest {

    private final SecretariaRepository repo = mock(SecretariaRepository.class);
    private final EnderecoRepository enderecoRepo = mock(EnderecoRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final ImagemService imagem = mock(ImagemService.class);
    private final RabbitMQProducer rabbit = mock(RabbitMQProducer.class);
    private final AgendamentoRepository agRepo = mock(AgendamentoRepository.class);
    private final SecretariaService service = new SecretariaService(repo, enderecoRepo, encoder, imagem, rabbit, agRepo);

    private SecretariaDTO dto;

    @BeforeEach
    void setUp() {
        dto = new SecretariaDTO();
        dto.setNome("Bia");
        dto.setEmail("bia@one.com");
        dto.setCpf("11144477735");
        dto.setIdade(LocalDate.of(1995, 5, 5));
        dto.setStatus(true);
        dto.setNotificacaoAtiva(true);
        dto.setSenha("segredo1");
        dto.setCargo("Recepção");
        EnderecoDTO e = new EnderecoDTO();
        e.setRua("Rua A");
        e.setNumero("1");
        e.setBairro("B");
        e.setCidade("C");
        e.setEstado("E");
        e.setCep("0");
        e.setUf("SP");
        dto.setEndereco(e);
        when(encoder.encode(any())).thenReturn("hash");
        when(enderecoRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repo.save(any(Secretaria.class))).thenAnswer(inv -> {
            Secretaria s = inv.getArgument(0);
            if (s.getId() == null) s.setId(5L);
            return s;
        });
    }

    private Secretaria secretaria() {
        Secretaria s = new Secretaria();
        s.setId(1L);
        s.setEmail("bia@one.com");
        s.setCpf("11144477735");
        s.setRole(Role.SECRETARIA);
        return s;
    }

    @Test
    void criaComEnderecoEEmail() {
        Secretaria s = service.criarSecretaria(dto);
        assertThat(s.getId()).isEqualTo(5L);
        assertThat(s.getRole()).isEqualTo(Role.SECRETARIA);
        assertThat(s.getEndereco().getRua()).isEqualTo("Rua A");
        verify(rabbit).enviarPraFilaDeEmails(any());
    }

    @Test
    void criaComImagemOuFotoEmTexto() {
        dto.setImagem(new MockMultipartFile("f", "a.png", "image/png", new byte[]{1}));
        when(imagem.uploadFotoSecretaria(any(), eq(5L))).thenReturn("s/5.png");
        assertThat(service.criarSecretaria(dto).getFoto()).isEqualTo("s/5.png");

        SecretariaDTO d2 = new SecretariaDTO();
        d2.setNome("X");
        d2.setEmail("x@x.com");
        d2.setCpf("1");
        d2.setSenha("s");
        d2.setFoto("f.png");
        d2.setRole(Role.ADMINISTRADOR);
        Secretaria s = service.criarSecretaria(d2);
        assertThat(s.getFoto()).isEqualTo("f.png");
        assertThat(s.getRole()).isEqualTo(Role.ADMINISTRADOR);
    }

    @Test
    void falhaNoUploadContinuaSemFoto() {
        dto.setImagem(new MockMultipartFile("f", "a.png", "image/png", new byte[]{1}));
        when(imagem.uploadFotoSecretaria(any(), anyLong())).thenThrow(new RuntimeException("x"));
        assertThat(service.criarSecretaria(dto).getFoto()).isNull();
    }

    @Test
    void criacaoRejeitaDuplicadosEAluno() {
        when(repo.existsByEmail("bia@one.com")).thenReturn(true);
        assertThatThrownBy(() -> service.criarSecretaria(dto)).isInstanceOf(EmailJaCadastradoException.class);
        when(repo.existsByEmail("bia@one.com")).thenReturn(false);
        when(repo.existsByCpf("11144477735")).thenReturn(true);
        assertThatThrownBy(() -> service.criarSecretaria(dto)).isInstanceOf(CpfJaCadastradoException.class);
        when(repo.existsByCpf("11144477735")).thenReturn(false);
        dto.setRole(Role.ALUNO);
        assertThatThrownBy(() -> service.criarSecretaria(dto)).isInstanceOf(OperacaoInvalidaException.class);
        dto.setRole(null);
        when(repo.save(any())).thenThrow(new IllegalStateException("db"));
        assertThatThrownBy(() -> service.criarSecretaria(dto)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void listaEBusca() {
        Secretaria s = secretaria();
        s.setEndereco(new Endereco());
        when(repo.findAll()).thenReturn(List.of(s));
        when(repo.findById(1L)).thenReturn(Optional.of(s));
        assertThat(service.listarTodosDTO()).hasSize(1);
        SecretariaResponseDTO r = service.buscarPorIdDTO(1L);
        assertThat(r.getRole()).isEqualTo("SECRETARIA");
        assertThat(r.getEndereco()).isNotNull();
        assertThatThrownBy(() -> service.buscarPorIdDTO(2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
        s.setRole(null);
        assertThat(service.toResponseDTO(s).getRole()).isNull();
    }

    @Test
    void atualizaTodosOsCampos() {
        Secretaria s = secretaria();
        when(repo.findById(1L)).thenReturn(Optional.of(s));
        dto.setEmail("nova@one.com");
        dto.setCpf("52998224725");
        dto.setFoto("f.png");
        dto.setObservacoes("o");
        dto.setTelefone("1");
        dto.setRole(Role.ADMINISTRADOR);
        SecretariaResponseDTO r = service.atualizarSecretaria(1L, dto);
        assertThat(r.getEmail()).isEqualTo("nova@one.com");
        assertThat(r.getCpf()).isEqualTo("52998224725");
        assertThat(r.getRole()).isEqualTo("ADMINISTRADOR");
        assertThat(r.getEndereco().getUf()).isEqualTo("SP");

        // endereço existente e campos vazios
        SecretariaDTO parcial = new SecretariaDTO();
        parcial.setSenha("");
        parcial.setEndereco(new EnderecoDTO());
        assertThat(service.atualizarSecretaria(1L, parcial).getEndereco().getRua()).isEqualTo("Rua A");
    }

    @Test
    void atualizacaoRejeitaDuplicadosAlunoEInexistente() {
        when(repo.findById(1L)).thenReturn(Optional.of(secretaria()));
        SecretariaDTO d = new SecretariaDTO();
        d.setEmail("outra@one.com");
        when(repo.existsByEmail("outra@one.com")).thenReturn(true);
        assertThatThrownBy(() -> service.atualizarSecretaria(1L, d)).isInstanceOf(EmailJaCadastradoException.class);
        SecretariaDTO d2 = new SecretariaDTO();
        d2.setCpf("999");
        when(repo.existsByCpf("999")).thenReturn(true);
        assertThatThrownBy(() -> service.atualizarSecretaria(1L, d2)).isInstanceOf(CpfJaCadastradoException.class);
        SecretariaDTO d3 = new SecretariaDTO();
        d3.setRole(Role.ALUNO);
        assertThatThrownBy(() -> service.atualizarSecretaria(1L, d3)).isInstanceOf(OperacaoInvalidaException.class);
        assertThatThrownBy(() -> service.atualizarSecretaria(2L, d3)).isInstanceOf(EntidadeNaoEncontradaException.class);
        when(repo.save(any())).thenThrow(new IllegalStateException("db"));
        assertThatThrownBy(() -> service.atualizarSecretaria(1L, new SecretariaDTO())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void salvaFoto() {
        Secretaria s = secretaria();
        s.setFoto("velha.png");
        when(repo.findById(1L)).thenReturn(Optional.of(s));
        when(imagem.uploadFotoSecretaria(any(), eq(1L))).thenReturn("nova.png");
        assertThat(service.salvarFoto(1L, null)).isEqualTo("nova.png");
        verify(imagem).removerObjeto("velha.png");
        assertThatThrownBy(() -> service.salvarFoto(2L, null)).isInstanceOf(EntidadeNaoEncontradaException.class);
    }

    @Test
    void exclui() {
        Secretaria s = secretaria();
        s.setFoto("f.png");
        when(repo.findById(1L)).thenReturn(Optional.of(s));
        service.excluirSecretaria(1L);
        verify(imagem).removerObjeto("f.png");
        verify(repo).deleteById(1L);
        assertThatThrownBy(() -> service.excluirSecretaria(2L)).isInstanceOf(EntidadeNaoEncontradaException.class);
        doThrow(new IllegalStateException("db")).when(repo).deleteById(1L);
        assertThatThrownBy(() -> service.excluirSecretaria(1L)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void dashboardVazio() {
        when(agRepo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of());
        when(agRepo.buscarAgendamentosPorDiaSemana(any(), any())).thenReturn(List.of());
        ResponsDashSecretariaAdmDTO r = service.respostaDashSecretariaAdm(30);
        assertThat(r.getQtdDeAlunosAtendidos()).isZero();
        assertThat(r.getQtdSessoesPorProfessor()).isEmpty();
    }

    @Test
    void dashboardAgrupaPorProfessorEContaAlunosUnicos() {
        Professor ana = new Professor();
        ana.setId(1L);
        ana.setNome("Ana");
        Professor bruno = new Professor();
        bruno.setId(2L);
        bruno.setNome("Bruno");
        Aluno a = new Aluno();
        a.setId(10L);
        AgendamentoAluno v = new AgendamentoAluno();
        v.setAluno(a);
        Agendamento ag1 = new Agendamento();
        ag1.setProfessor(ana);
        ag1.setAgendamentoAlunos(Set.of(v));
        Agendamento ag2 = new Agendamento();
        ag2.setProfessor(ana);
        Agendamento ag3 = new Agendamento();
        ag3.setProfessor(bruno);
        AgendamentoAluno v2 = new AgendamentoAluno();
        v2.setAluno(a);
        ag3.setAgendamentoAlunos(Set.of(v2));
        when(agRepo.buscarAgendamentosPorIntervalo(any(), any())).thenReturn(List.of(ag3, ag1, ag2));
        List<Object[]> dias = new ArrayList<>();
        dias.add(new Object[]{"MONDAY", 2L});
        dias.add(new Object[]{null, null});
        when(agRepo.buscarAgendamentosPorDiaSemana(any(), any())).thenReturn(dias);

        ResponsDashSecretariaAdmDTO r = service.respostaDashSecretariaAdm(7);
        assertThat(r.getAgendamentosPorDias()).hasSize(1);
        assertThat(r.getQtdSessoesPorProfessor()).extracting("nomeProfessor").containsExactly("Ana", "Bruno");
        assertThat(r.getQtdSessoesPorProfessor()).extracting("totalAgendamentosPorProfessor").containsExactly(2L, 1L);
        assertThat(r.getQtdDeAlunosAtendidos()).isEqualTo(1);
    }
}
