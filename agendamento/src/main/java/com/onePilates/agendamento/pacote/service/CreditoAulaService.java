package com.onePilates.agendamento.pacote.service;

import com.onePilates.agendamento.agendamento.repository.AgendamentoAlunoRepository;
import com.onePilates.agendamento.pacote.dto.CreditoEspecialidadeDTO;
import com.onePilates.agendamento.pacote.dto.PacoteResponseDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resumo dos créditos de aula do aluno por especialidade: restantes, já utilizados e reservados em aulas futuras. */
@Service
public class CreditoAulaService {

    private final PacoteAulaService pacoteService;
    private final AgendamentoAlunoRepository agendamentoAlunoRepository;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public CreditoAulaService(PacoteAulaService pacoteService, AgendamentoAlunoRepository agendamentoAlunoRepository) {
        this(pacoteService, agendamentoAlunoRepository, Clock.systemDefaultZone());
    }

    CreditoAulaService(PacoteAulaService pacoteService, AgendamentoAlunoRepository agendamentoAlunoRepository,
                       Clock clock) {
        this.pacoteService = pacoteService;
        this.agendamentoAlunoRepository = agendamentoAlunoRepository;
        this.clock = clock;
    }

    /**
     * Todas as especialidades, em ordem alfabética (a equipe edita qualquer uma).
     * Com {@code soComMovimento}, só as que têm saldo ou uso, como o aluno vê.
     */
    @Transactional(readOnly = true)
    public List<CreditoEspecialidadeDTO> resumo(Long alunoId, boolean soComMovimento) {
        List<PacoteResponseDTO> saldos = pacoteService.listar(alunoId);
        Map<Long, int[]> uso = new HashMap<>();
        for (Object[] linha : agendamentoAlunoRepository.contarCreditosDebitados(alunoId, LocalDateTime.now(clock))) {
            int total = ((Number) linha[1]).intValue();
            int passados = linha[2] == null ? 0 : ((Number) linha[2]).intValue();
            uso.put(((Number) linha[0]).longValue(), new int[]{passados, total - passados});
        }
        return saldos.stream()
                .map(p -> {
                    int[] u = uso.getOrDefault(p.especialidadeId(), new int[]{0, 0});
                    return new CreditoEspecialidadeDTO(p.especialidadeId(), p.especialidade(), p.saldo(), u[0], u[1]);
                })
                .filter(c -> !soComMovimento || c.restantes() != 0 || c.utilizados() > 0 || c.agendados() > 0)
                .toList();
    }
}
