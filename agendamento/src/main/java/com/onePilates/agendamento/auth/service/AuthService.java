package com.onePilates.agendamento.auth.service;

import com.onePilates.agendamento.administrador.repository.AdministradorRepository;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.auth.dto.LoginDTO;
import com.onePilates.agendamento.auth.dto.LoginResponseDTO;
import com.onePilates.agendamento.auth.dto.NovaSenhaResponseDTO;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.email.dto.CodigoAcessoEmailDTO;
import com.onePilates.agendamento.email.dto.EmailRequestDTO;
import com.onePilates.agendamento.email.service.RabbitMQProducer;
import com.onePilates.agendamento.especialidade.dto.EspecialidadeResponseDTO;
import com.onePilates.agendamento.exception.BusinessException;
import com.onePilates.agendamento.exception.CodigoExpiradoException;
import com.onePilates.agendamento.exception.CodigoInvalidoException;
import com.onePilates.agendamento.exception.CredenciaisInvalidasException;
import com.onePilates.agendamento.exception.EntidadeNaoEncontradaException;
import com.onePilates.agendamento.exception.OperacaoInvalidaException;
import com.onePilates.agendamento.exception.PerfilInativoException;
import com.onePilates.agendamento.funcionario.dto.FuncionarioLoginDTO;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.enums.Role;
import com.onePilates.agendamento.model.enums.TipoEmail;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.secretaria.repository.SecretariaRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Paths;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.security.SecureRandom;
import java.time.ZoneId;
import java.util.stream.Collectors;

@Service
public class AuthService {

    /** Código de verificação de troca de senha: precisa ser imprevisível, por isso SecureRandom (um só, reaproveitado). */
    private static final SecureRandom GERADOR_CODIGO = new SecureRandom();

    /** Minutos desde a criação do código, com fuso explícito para a conta não variar com horário de verão. */
    private static long minutosDesde(LocalDateTime momento) {
        if (momento == null) return Long.MAX_VALUE; // sem data de criação: trata como expirado
        ZoneId fuso = ZoneId.systemDefault();
        return Duration.between(momento.atZone(fuso), java.time.ZonedDateTime.now(fuso)).toMinutes();
    }


    private static final Logger logger = LoggerFactory.getLogger(AuthService.class);

    private final AdministradorRepository administradorRepository;
    private final ProfessorRepository professorRepository;
    private final SecretariaRepository secretariaRepository;
    private final PasswordEncoder passwordEncoder;
    private final FuncionarioRepository funcionarioRepository;
    private final JwtUtil jwtUtil;
    private final RabbitMQProducer rabbitMQ;
    private final AlunoRepository alunoRepository;

    public AuthService(AdministradorRepository administradorRepository, ProfessorRepository professorRepository, SecretariaRepository secretariaRepository, PasswordEncoder passwordEncoder, FuncionarioRepository funcionarioRepository, JwtUtil jwtUtil, RabbitMQProducer rabbitMQ) {
        this(administradorRepository, professorRepository, secretariaRepository, passwordEncoder, funcionarioRepository, jwtUtil, rabbitMQ, null);
    }

    @Autowired
    public AuthService(AdministradorRepository administradorRepository, ProfessorRepository professorRepository, SecretariaRepository secretariaRepository, PasswordEncoder passwordEncoder, FuncionarioRepository funcionarioRepository, JwtUtil jwtUtil, RabbitMQProducer rabbitMQ, AlunoRepository alunoRepository) {
        this.alunoRepository = alunoRepository;
        this.administradorRepository = administradorRepository;
        this.professorRepository = professorRepository;
        this.secretariaRepository = secretariaRepository;
        this.passwordEncoder = passwordEncoder;
        this.funcionarioRepository = funcionarioRepository;
        this.jwtUtil = jwtUtil;
        this.rabbitMQ = rabbitMQ;
    }

    public LoginResponseDTO authenticate(LoginDTO request) {
        logger.info("Tentativa de autenticação para email: {}", request.getEmail());
        try {
            Optional<Funcionario> encontrado = buscarFuncionarioOpcional(request.getEmail());
            if (encontrado.isEmpty()) {
                // não é funcionário: tenta como aluno (lança "não encontrado" se também não for)
                return autenticarAluno(request);
            }
            Funcionario funcionario = encontrado.get();

            if (!passwordEncoder.matches(request.getSenha(), funcionario.getSenha())) {
                throw new CredenciaisInvalidasException("Credenciais inválidas");
            }
            if (funcionario.getStatus() == null || funcionario.getStatus() == false) {
                throw new PerfilInativoException("Perfil inativo, contate o administrador do sistema para reativação");
            }

        String token = jwtUtil.generateToken(funcionario);

        FuncionarioLoginDTO funcionarioDTO;

        if (funcionario.getRole() == Role.PROFESSOR && funcionario instanceof Professor professor) {

            List<EspecialidadeResponseDTO> especialidades = professor.getEspecialidades()
                    .stream()
                    .map(e -> new EspecialidadeResponseDTO(e.getId(), e.getNome()))
                    .collect(Collectors.toList());

            funcionarioDTO = new FuncionarioLoginDTO(
                    funcionario.getId(),
                    funcionario.getNome(),
                    funcionario.getEmail(),
                    funcionario.getRole(),
                    funcionario.getCpf(),
                    funcionario.getDataNascimento(),
                    funcionario.getStatus(),
                    funcionario.getFoto(),
                    funcionario.getObservacoes(),
                    funcionario.getNotificacaoAtiva(),
                    funcionario.getCargo(),
                    funcionario.getEndereco(),
                    funcionario.getTelefone(),
                    especialidades,
                    funcionario.getPrimeiroAcesso()
            );


        } else {

            funcionarioDTO = new FuncionarioLoginDTO(
                    funcionario.getId(),
                    funcionario.getNome(),
                    funcionario.getEmail(),
                    funcionario.getRole(),
                    funcionario.getCpf(),
                    funcionario.getDataNascimento(),
                    funcionario.getStatus(),
                    funcionario.getFoto(),
                    funcionario.getObservacoes(),
                    funcionario.getNotificacaoAtiva(),
                    funcionario.getCargo(),
                    funcionario.getEndereco(),
                    funcionario.getTelefone(),
                    funcionario.getPrimeiroAcesso()
            );
            }

            LoginResponseDTO response = new LoginResponseDTO(token, funcionario.getRole().name(), funcionarioDTO);
            logger.info("Autenticação bem-sucedida para email: {}", request.getEmail());
            return response;
        } catch (BusinessException e) {
            logger.warn("Falha na autenticação para email {}: {}", request.getEmail(), e.getMessage());
            throw e;
        } catch (Exception e) {
            logger.error("Erro inesperado na autenticação para email: {}", request.getEmail(), e);
            throw e;
        }
    }



    private Optional<Funcionario> buscarFuncionarioOpcional(String email) {
        return administradorRepository.findByEmail(email)
                .map(f -> (Funcionario) f)
                .or(() -> professorRepository.findByEmail(email).map(f -> (Funcionario) f))
                .or(() -> secretariaRepository.findByEmail(email).map(f -> (Funcionario) f));
    }

    private Funcionario buscarFuncionarioPorEmail(String email) {
        return buscarFuncionarioOpcional(email)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Usuário não encontrado"));
    }

    private Aluno buscarAlunoPorEmail(String email) {
        if (alunoRepository == null) {
            throw new EntidadeNaoEncontradaException("Usuário não encontrado");
        }
        return alunoRepository.findByEmail(email)
                .orElseThrow(() -> new EntidadeNaoEncontradaException("Usuário não encontrado"));
    }

    /** Login do aluno: mesma resposta do funcionário, com perfil ALUNO e sem as observações internas. */
    private LoginResponseDTO autenticarAluno(LoginDTO request) {
        Aluno aluno = buscarAlunoPorEmail(request.getEmail());

        if (aluno.getSenha() == null || !passwordEncoder.matches(request.getSenha(), aluno.getSenha())) {
            throw new CredenciaisInvalidasException("Credenciais inválidas");
        }
        if (!Boolean.TRUE.equals(aluno.getStatus())) {
            throw new PerfilInativoException("Perfil inativo, contate o administrador do sistema para reativação");
        }

        String token = jwtUtil.generateToken(aluno.getEmail(), Role.ALUNO);
        FuncionarioLoginDTO alunoDTO = new FuncionarioLoginDTO(
                aluno.getId(),
                aluno.getNome(),
                aluno.getEmail(),
                Role.ALUNO,
                aluno.getCpf(),
                aluno.getDataNascimento(),
                aluno.getStatus(),
                null,
                null,
                aluno.getNotificacaoAtiva(),
                null,
                aluno.getEndereco(),
                aluno.getTipoContato(),
                aluno.getPrimeiroAcesso()
        );
        logger.info("Autenticação de aluno bem-sucedida para email: {}", request.getEmail());
        return new LoginResponseDTO(token, Role.ALUNO.name(), alunoDTO);
    }

    @Transactional
    public String criarCodigoVerificacao(String email) {
        logger.info("Tentativa de criar código de verificação para email: {}", email);
        try {
            if (buscarFuncionarioOpcional(email).isEmpty()) {
                return criarCodigoVerificacaoAluno(email);
            }
            Funcionario funcionario = buscarFuncionarioPorEmail(email);

            String codigoVerificacao = String.format("%05d", GERADOR_CODIGO.nextInt(100000));
            funcionario.setCodigoVerificacao(codigoVerificacao);
            funcionario.setDataUltimaCriacaoCodigo(LocalDateTime.now());

            funcionarioRepository.save(funcionario);

            CodigoAcessoEmailDTO codigoAcessoEmailDTO = new CodigoAcessoEmailDTO();
            codigoAcessoEmailDTO.setCodigo(codigoVerificacao);
            codigoAcessoEmailDTO.setNomeFuncionario(funcionario.getNome());

            EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
            emailRequestDTO.setPayload(codigoAcessoEmailDTO);
            emailRequestDTO.setTypeEmail(TipoEmail.CODIGO_ACESSO);
            emailRequestDTO.setDestinatario(funcionario.getEmail());


            try {
                rabbitMQ.enviarPraFilaDeEmails(emailRequestDTO);
                logger.info("Código de verificação criado e enviado para a fila de emails");
            } catch (Exception e) {
                throw new OperacaoInvalidaException("Erro ao enviar o e-mail de verificação para a fila de emails.");
            }

            return "Código enviado para o e-mail do funcionário.";
        } catch (BusinessException e) {
            logger.warn("Falha ao criar código de verificação para email {}: {}", email, e.getMessage());
            throw e;
        } catch (Exception e) {
            logger.error("Erro inesperado ao criar código de verificação para email: {}", email, e);
            throw e;
        }
    }


    private String criarCodigoVerificacaoAluno(String email) {
        Aluno aluno = buscarAlunoPorEmail(email);

        String codigoVerificacao = String.format("%05d", GERADOR_CODIGO.nextInt(100000));
        aluno.setCodigoVerificacao(codigoVerificacao);
        aluno.setDataUltimaCriacaoCodigo(LocalDateTime.now());
        alunoRepository.save(aluno);

        CodigoAcessoEmailDTO codigoAcessoEmailDTO = new CodigoAcessoEmailDTO();
        codigoAcessoEmailDTO.setCodigo(codigoVerificacao);
        codigoAcessoEmailDTO.setNomeFuncionario(aluno.getNome());

        EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
        emailRequestDTO.setPayload(codigoAcessoEmailDTO);
        emailRequestDTO.setTypeEmail(TipoEmail.CODIGO_ACESSO);
        emailRequestDTO.setDestinatario(aluno.getEmail());

        try {
            rabbitMQ.enviarPraFilaDeEmails(emailRequestDTO);
        } catch (Exception e) {
            throw new OperacaoInvalidaException("Erro ao enviar o e-mail de verificação para a fila de emails.");
        }
        return "Código enviado para o seu e-mail.";
    }

    private Boolean validarCodigoVerificacaoAluno(String email, String codigoVerificacao) {
        Aluno aluno = buscarAlunoPorEmail(email);

        if (aluno.getCodigoVerificacao() == null || !aluno.getCodigoVerificacao().equals(codigoVerificacao)) {
            throw new CodigoInvalidoException("Código inválido");
        }
        if (minutosDesde(aluno.getDataUltimaCriacaoCodigo()) > 5) {
            throw new CodigoExpiradoException("Código expirado");
        }
        return true;
    }

    public Boolean validarCodigoVerificacao(String email, String codigoVerificacao) {
        logger.info("Tentativa de validar código de verificação para email: {}", email);
        try {
            if (buscarFuncionarioOpcional(email).isEmpty()) {
                return validarCodigoVerificacaoAluno(email, codigoVerificacao);
            }
            Funcionario funcionario = buscarFuncionarioPorEmail(email);

            // sem código gerado (ou nunca pedido) é código inválido, não erro 500
            if (funcionario.getCodigoVerificacao() == null || !funcionario.getCodigoVerificacao().equals(codigoVerificacao)
                    || funcionario.getDataUltimaCriacaoCodigo() == null) {
                throw new CodigoInvalidoException("Código inválido");
            }

            if (minutosDesde(funcionario.getDataUltimaCriacaoCodigo()) > 5) {
                throw new CodigoExpiradoException("Código expirado");
            }

            logger.info("Código de verificação validado com sucesso para email: {}", email);
            return true;
        } catch (BusinessException e) {
            logger.warn("Falha ao validar código de verificação para email {}: {}", email, e.getMessage());
            throw e;
        } catch (Exception e) {
            logger.error("Erro inesperado ao validar código de verificação para email: {}", email, e);
            throw e;
        }
    }

    @Transactional
    public NovaSenhaResponseDTO novaSenha(String senha, String email) {
        logger.info("Tentativa de alterar senha para email: {}", email);
        try {
            if (buscarFuncionarioOpcional(email).isEmpty()) {
                Aluno aluno = buscarAlunoPorEmail(email);
                aluno.setPrimeiroAcesso(false);
                aluno.setSenha(passwordEncoder.encode(senha));
                alunoRepository.save(aluno);
                NovaSenhaResponseDTO respostaAluno = new NovaSenhaResponseDTO();
                respostaAluno.setMensagem("Senha alterada com sucesso");
                return respostaAluno;
            }
            Funcionario funcionario = buscarFuncionarioPorEmail(email);
            if (Boolean.TRUE.equals(funcionario.getPrimeiroAcesso())) {
                funcionario.setPrimeiroAcesso(false);
            }
            funcionario.setSenha(passwordEncoder.encode(senha));
            funcionarioRepository.save(funcionario);
            NovaSenhaResponseDTO dtoResponse = new NovaSenhaResponseDTO();
            dtoResponse.setMensagem("Senha alterada com sucesso");
            logger.info("Senha alterada com sucesso para email: {}", email);
            return dtoResponse;
        } catch (BusinessException e) {
            logger.warn("Falha ao alterar senha para email {}: {}", email, e.getMessage());
            throw e;
        } catch (Exception e) {
            logger.error("Erro inesperado ao alterar senha para email: {}", email, e);
            throw e;
        }
    }
}
