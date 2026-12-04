package com.onePilates.agendamento.auth.service;

import com.onePilates.agendamento.administrador.repository.AdministradorRepository;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.auth.dto.LoginDTO;
import com.onePilates.agendamento.auth.dto.LoginResponseDTO;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.email.dto.EmailRequestDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.exception.CodigoExpiradoException;
import com.onePilates.agendamento.exception.CodigoInvalidoException;
import com.onePilates.agendamento.exception.CredenciaisInvalidasException;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.exception.PerfilInativoException;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Administrador;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Secretaria;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.model.enums.TipoEmail;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.secretaria.repository.SecretariaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** Login, código de verificação e troca de senha dos funcionários. */
class AuthServiceFuncionarioTest {

    private AdministradorRepository admins;
    private ProfessorRepository professores;
    private SecretariaRepository secretarias;
    private PasswordEncoder encoder;
    private FuncionarioRepository funcionarios;
    private JwtUtil jwt;
    private RabbitMQProducer rabbit;
    private AlunoRepository alunos;
    private AuthService service;

    @BeforeEach
    void setUp() {
        admins = mock(AdministradorRepository.class);
        professores = mock(ProfessorRepository.class);
        secretarias = mock(SecretariaRepository.class);
        encoder = mock(PasswordEncoder.class);
        funcionarios = mock(FuncionarioRepository.class);
        jwt = mock(JwtUtil.class);
        rabbit = mock(RabbitMQProducer.class);
        alunos = mock(AlunoRepository.class);
        service = new AuthService(admins, professores, secretarias, encoder, funcionarios, jwt, rabbit, alunos);
        when(admins.findByEmail(anyString())).thenReturn(Optional.empty());
        when(professores.findByEmail(anyString())).thenReturn(Optional.empty());
        when(secretarias.findByEmail(anyString())).thenReturn(Optional.empty());
        when(alunos.findByEmail(anyString())).thenReturn(Optional.empty());
        when(encoder.matches("certa", "hash")).thenReturn(true);
        when(jwt.generateToken(any(com.onePilates.agendamento.model.Funcionario.class))).thenReturn("token");
    }

    private static LoginDTO login(String email, String senha) {
        LoginDTO dto = new LoginDTO();
        dto.setEmail(email);
        dto.setSenha(senha);
        return dto;
    }

    private static Professor professor(boolean ativo) {
        Professor p = new Professor();
        p.setId(3L);
        p.setNome("Camila");
        p.setEmail("prof@x.com");
        p.setSenha("hash");
        p.setRole(Role.PROFESSOR);
        p.setStatus(ativo);
        Especialidade e = new Especialidade();
        e.setId(1L);
        e.setNome("Pilates");
        p.setEspecialidades(Set.of(e));
        return p;
    }

    private static Secretaria secretaria() {
        Secretaria s = new Secretaria();
        s.setId(4L);
        s.setNome("Marina");
        s.setEmail("sec@x.com");
        s.setSenha("hash");
        s.setRole(Role.SECRETARIA);
        s.setStatus(true);
        s.setPrimeiroAcesso(true);
        return s;
    }

    @Test
    void loginDoProfessorTrazEspecialidades() {
        when(professores.findByEmail("prof@x.com")).thenReturn(Optional.of(professor(true)));

        LoginResponseDTO r = service.authenticate(login("prof@x.com", "certa"));

        assertThat(r.getToken()).isEqualTo("token");
        assertThat(r.getRole()).isEqualTo("PROFESSOR");
        assertThat(r.getFuncionario().getEspecialidades()).hasSize(1);
    }

    @Test
    void loginDaSecretariaEDoAdministrador() {
        when(secretarias.findByEmail("sec@x.com")).thenReturn(Optional.of(secretaria()));
        assertThat(service.authenticate(login("sec@x.com", "certa")).getRole()).isEqualTo("SECRETARIA");

        Administrador admin = new Administrador();
        admin.setId(1L);
        admin.setEmail("adm@x.com");
        admin.setSenha("hash");
        admin.setRole(Role.ADMINISTRADOR);
        admin.setStatus(true);
        when(admins.findByEmail("adm@x.com")).thenReturn(Optional.of(admin));
        assertThat(service.authenticate(login("adm@x.com", "certa")).getRole()).isEqualTo("ADMINISTRADOR");
    }

    @Test
    void loginRecusaSenhaErradaPerfilInativoEUsuarioInexistente() {
        when(professores.findByEmail("prof@x.com")).thenReturn(Optional.of(professor(true)));
        assertThatThrownBy(() -> service.authenticate(login("prof@x.com", "errada")))
                .isInstanceOf(CredenciaisInvalidasException.class);

        Professor inativo = professor(false);
        when(professores.findByEmail("inativo@x.com")).thenReturn(Optional.of(inativo));
        assertThatThrownBy(() -> service.authenticate(login("inativo@x.com", "certa")))
                .isInstanceOf(PerfilInativoException.class);
        inativo.setStatus(null);
        assertThatThrownBy(() -> service.authenticate(login("inativo@x.com", "certa")))
                .isInstanceOf(PerfilInativoException.class);

        assertThatThrownBy(() -> service.authenticate(login("ninguem@x.com", "certa")))
                .isInstanceOf(EntidadeNaoEncontradaException.class);

        when(jwt.generateToken(any(com.onePilates.agendamento.model.Funcionario.class)))
                .thenThrow(new IllegalStateException("chave"));
        assertThatThrownBy(() -> service.authenticate(login("prof@x.com", "certa")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void criarCodigoGravaEEnviaEmail() {
        Secretaria s = secretaria();
        when(secretarias.findByEmail("sec@x.com")).thenReturn(Optional.of(s));

        assertThat(service.criarCodigoVerificacao("sec@x.com")).contains("funcionário");

        assertThat(s.getCodigoVerificacao()).hasSize(5);
        verify(funcionarios).save(s);
        ArgumentCaptor<EmailRequestDTO> email = ArgumentCaptor.forClass(EmailRequestDTO.class);
        verify(rabbit).enviarPraFilaDeEmails(email.capture());
        assertThat(email.getValue().getTypeEmail()).isEqualTo(TipoEmail.CODIGO_ACESSO);
        assertThat(email.getValue().getDestinatario()).isEqualTo("sec@x.com");
    }

    @Test
    void criarCodigoFalhaSeAFilaCairOuOUsuarioNaoExistir() {
        when(secretarias.findByEmail("sec@x.com")).thenReturn(Optional.of(secretaria()));
        doThrow(new RuntimeException("rabbit fora")).when(rabbit).enviarPraFilaDeEmails(any());
        assertThatThrownBy(() -> service.criarCodigoVerificacao("sec@x.com"))
                .isInstanceOf(OperacaoInvalidaException.class);

        assertThatThrownBy(() -> service.criarCodigoVerificacao("ninguem@x.com"))
                .isInstanceOf(EntidadeNaoEncontradaException.class);

        when(funcionarios.save(any())).thenThrow(new IllegalStateException("banco"));
        assertThatThrownBy(() -> service.criarCodigoVerificacao("sec@x.com"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void validarCodigoConfereValorEValidade() {
        Secretaria s = secretaria();
        s.setCodigoVerificacao("12345");
        s.setDataUltimaCriacaoCodigo(LocalDateTime.now().minusMinutes(1));
        when(secretarias.findByEmail("sec@x.com")).thenReturn(Optional.of(s));

        assertThat(service.validarCodigoVerificacao("sec@x.com", "12345")).isTrue();
        assertThatThrownBy(() -> service.validarCodigoVerificacao("sec@x.com", "00000"))
                .isInstanceOf(CodigoInvalidoException.class);

        s.setDataUltimaCriacaoCodigo(LocalDateTime.now().minusMinutes(10));
        assertThatThrownBy(() -> service.validarCodigoVerificacao("sec@x.com", "12345"))
                .isInstanceOf(CodigoExpiradoException.class);

        s.setCodigoVerificacao(null);
        assertThatThrownBy(() -> service.validarCodigoVerificacao("sec@x.com", "12345"))
                .isInstanceOf(CodigoInvalidoException.class);
        s.setCodigoVerificacao("12345");
        s.setDataUltimaCriacaoCodigo(null);
        assertThatThrownBy(() -> service.validarCodigoVerificacao("sec@x.com", "12345"))
                .isInstanceOf(CodigoInvalidoException.class);
    }

    @Test
    void novaSenhaEncerraOPrimeiroAcesso() {
        Secretaria s = secretaria();
        when(secretarias.findByEmail("sec@x.com")).thenReturn(Optional.of(s));
        when(encoder.encode("nova")).thenReturn("novo-hash");

        assertThat(service.novaSenha("nova", "sec@x.com").getMensagem()).isEqualTo("Senha alterada com sucesso");
        assertThat(s.getPrimeiroAcesso()).isFalse();
        assertThat(s.getSenha()).isEqualTo("novo-hash");
        verify(funcionarios).save(s);

        assertThat(service.novaSenha("nova", "sec@x.com").getMensagem()).isEqualTo("Senha alterada com sucesso");

        assertThatThrownBy(() -> service.novaSenha("nova", "ninguem@x.com"))
                .isInstanceOf(EntidadeNaoEncontradaException.class);
        when(funcionarios.save(any())).thenThrow(new IllegalStateException("banco"));
        assertThatThrownBy(() -> service.novaSenha("nova", "sec@x.com")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void semRepositorioDeAlunosOLoginDeAlunoNaoExiste() {
        AuthService antigo = new AuthService(admins, professores, secretarias, encoder, funcionarios, jwt, rabbit);
        assertThatThrownBy(() -> antigo.authenticate(login("aluno@x.com", "certa")))
                .isInstanceOf(EntidadeNaoEncontradaException.class);
    }
}
