package com.onePilates.agendamento.auth.security;

import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import com.onePilates.agendamento.model.Funcionario;
import com.onePilates.agendamento.model.enums.Role;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/**
 * Ajuda a descobrir quem fez a requisição. O principal é o e-mail (vem do JwtAuthFilter)
 * e a authority é o nome do perfil (ADMINISTRADOR, SECRETARIA, PROFESSOR ou ALUNO).
 */
@Component
public class UsuarioLogado {

    private final FuncionarioRepository funcionarioRepository;

    public UsuarioLogado(FuncionarioRepository funcionarioRepository) {
        this.funcionarioRepository = funcionarioRepository;
    }

    public static boolean temPerfil(Authentication authentication, Role role) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> role.name().equals(a.getAuthority()));
    }

    /** Funcionário dono do token; lança 403 se o token não for de funcionário. */
    public Funcionario funcionario(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new AccessDeniedException("Usuário não autenticado");
        }
        return funcionarioRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new AccessDeniedException("Usuário não encontrado entre os funcionários"));
    }

    /** O professor só acessa os próprios dados; admin e secretaria acessam qualquer professor. */
    public void exigirProfessorProprioOuGestao(Authentication authentication, Long professorId) {
        if (temPerfil(authentication, Role.ADMINISTRADOR) || temPerfil(authentication, Role.SECRETARIA)) {
            return;
        }
        if (temPerfil(authentication, Role.PROFESSOR) && funcionario(authentication).getId().equals(professorId)) {
            return;
        }
        throw new AccessDeniedException("Você só pode acessar os seus próprios dados");
    }
}
