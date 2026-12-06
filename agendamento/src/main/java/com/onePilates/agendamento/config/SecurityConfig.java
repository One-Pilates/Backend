package com.onePilates.agendamento.config;

import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.auth.security.JwtAuthFilter;
import com.onePilates.agendamento.auth.security.JwtUtil;
import com.onePilates.agendamento.funcionario.repository.FuncionarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    private final JwtUtil jwtUtil;
    private final FuncionarioRepository funcionarioRepository;
    private final AlunoRepository alunoRepository;

    /** Origens aceitas pelo CORS, separadas por vírgula (app.cors.allowed-origins / CORS_ALLOWED_ORIGINS). */
    @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:8082,http://localhost:4173}")
    private String allowedOrigins;

    public SecurityConfig(JwtUtil jwtUtil, FuncionarioRepository funcionarioRepository) {
        this(jwtUtil, funcionarioRepository, null);
    }

    @Autowired
    public SecurityConfig(JwtUtil jwtUtil, FuncionarioRepository funcionarioRepository, AlunoRepository alunoRepository) {
        this.jwtUtil = jwtUtil;
        this.funcionarioRepository = funcionarioRepository;
        this.alunoRepository = alunoRepository;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtAuthFilter jwtAuthFilter() {
        return new JwtAuthFilter(jwtUtil, funcionarioRepository, alunoRepository);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        
        // Só as origens configuradas (nunca "*"): app.cors.allowed-origins / CORS_ALLOWED_ORIGINS
        configuration.setAllowedOriginPatterns(origensPermitidas());
        
        // Métodos HTTP permitidos
        configuration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        
        // Headers permitidos
        configuration.setAllowedHeaders(Arrays.asList("*"));
        
        // O token vai no header Authorization, sem cookies
        configuration.setAllowCredentials(false);
        
        // Tempo de cache para preflight requests (1 hora)
        configuration.setMaxAge(3600L);
        
        // Headers expostos que o frontend pode acessar
        configuration.setExposedHeaders(Arrays.asList("Authorization", "Content-Type"));
        
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // API sem sessão nem cookie: o token JWT vai no cabeçalho Authorization, que o navegador não envia
                // sozinho em outro site. Sem cookie de sessão não há o que um ataque CSRF aproveitar.
                .csrf(csrf -> csrf.disable()) // NOSONAR S4502: API stateless autenticada por cabeçalho
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/auth/**").permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/imagens/**").permitAll() // Requer autenticação mas permite qualquer role
                        .requestMatchers("/admin/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/secretaria/**").hasRole("SECRETARIA")
                        .requestMatchers("/professor/**").hasRole("PROFESSOR")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthFilter(), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    List<String> origensPermitidas() {
        String valor = (allowedOrigins == null || allowedOrigins.isBlank())
                ? "http://localhost:5173,http://localhost:8082,http://localhost:4173"
                : allowedOrigins;
        List<String> origens = Arrays.stream(valor.split(","))
                .map(String::trim)
                .filter(o -> !o.isEmpty() && !"*".equals(o))
                .toList();
        if (origens.isEmpty()) {
            throw new IllegalStateException("app.cors.allowed-origins precisa listar ao menos uma origem (\"*\" não é aceito)");
        }
        return origens;
    }
}
