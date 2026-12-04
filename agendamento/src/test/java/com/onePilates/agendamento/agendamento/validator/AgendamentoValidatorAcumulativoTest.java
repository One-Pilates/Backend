package com.onePilates.agendamento.agendamento.validator;

import com.onePilates.agendamento.agendamento.dto.AgendamentoDTO;
import com.onePilates.agendamento.agendamento.repository.AgendamentoRepository;
import com.onePilates.agendamento.aluno.repository.AlunoRepository;
import com.onePilates.agendamento.ausencia.repository.AusenciaRepository;
import com.onePilates.agendamento.especialidade.repository.EspecialidadeRepository;
import com.onePilates.agendamento.model.Agendamento;
import com.onePilates.agendamento.model.Aluno;
import com.onePilates.agendamento.model.Ausencia;
import com.onePilates.agendamento.model.Especialidade;
import com.onePilates.agendamento.model.Professor;
import com.onePilates.agendamento.model.Sala;
import com.onePilates.agendamento.model.enums.DiaSemana;
import com.onePilates.agendamento.professor.repository.ProfessorRepository;
import com.onePilates.agendamento.sala.repository.SalaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Cobre as versões que acumulam os erros em vez de lançar exceção no primeiro. */
class AgendamentoValidatorAcumulativoTest {

    private SalaRepository salas;
    private ProfessorRepository professores;
    private EspecialidadeRepository especialidades;
    private AlunoRepository alunos;
    private AusenciaRepository ausencias;
    private AgendamentoRepository agendamentos;
    private AgendamentoValidator validator;

    private Especialidade pilates;
    private Especialidade rpg;
    private Sala sala;
    private Professor professor;
    private Aluno ana;
    private Aluno bia;
    private AgendamentoDTO dto;
    private LocalDateTime quarta10;

    @BeforeEach
    void setUp() {
        salas = mock(SalaRepository.class);
        professores = mock(ProfessorRepository.class);
        especialidades = mock(EspecialidadeRepository.class);
        alunos = mock(AlunoRepository.class);
        ausencias = mock(AusenciaRepository.class);
        agendamentos = mock(AgendamentoRepository.class);
        validator = new AgendamentoValidator(salas, professores, especialidades, alunos, ausencias, agendamentos);

        pilates = new Especialidade();
        pilates.setId(1L);
        pilates.setNome("Pilates");
        rpg = new Especialidade();
        rpg.setId(2L);
        rpg.setNome("RPG");

        sala = new Sala();
        sala.setId(10L);
        sala.setNome("Sala Grande");
        sala.setQuantidadeMaximaAlunos(4);
        sala.setQuantidadeEquipamentosPCD(1);
        sala.setEspecialidades(Set.of(pilates));

        professor = new Professor();
        professor.setId(20L);
        professor.setNome("Camila");
        professor.setStatus(true);
        professor.setEspecialidades(Set.of(pilates));

        ana = aluno(1L, "Ana", true, false);
        bia = aluno(2L, "Bia", true, false);

        quarta10 = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.WEDNESDAY)).atTime(10, 0);
        dto = new AgendamentoDTO();
        dto.setDataHora(quarta10);
        dto.setSalaId(10L);
        dto.setProfessorId(20L);
        dto.setEspecialidadeId(1L);
        dto.setAlunoIds(Set.of(1L, 2L));

        when(salas.findById(10L)).thenReturn(Optional.of(sala));
        when(professores.findById(20L)).thenReturn(Optional.of(professor));
        when(especialidades.findById(1L)).thenReturn(Optional.of(pilates));
        when(especialidades.findById(2L)).thenReturn(Optional.of(rpg));
        when(alunos.findAllById(any())).thenReturn(List.of(ana, bia));
        when(ausencias.findByProfessorId(20L)).thenReturn(List.of());
        when(agendamentos.findAgendamentosByAlunoAndDataHoraExcludingId(any(), any(), any())).thenReturn(List.of());
    }

    private static Aluno aluno(long id, String nome, boolean ativo, boolean pcd) {
        Aluno a = new Aluno();
        a.setId(id);
        a.setNome(nome);
        a.setStatus(ativo);
        a.setAlunoComLimitacoesFisicas(pcd);
        return a;
    }

    private List<Function<AgendamentoDTO, List<String>>> variantes() {
        return List.of(validator::validarCriacao, validator::validarCriacaoListandoErros);
    }

    @Test
    void semProblemasNaoHaErros() {
        for (Function<AgendamentoDTO, List<String>> v : variantes()) {
            assertThat(v.apply(dto)).isEmpty();
        }
    }

    @Test
    void entidadesInexistentesSaoListadas() {
        dto.setSalaId(99L);
        dto.setProfessorId(98L);
        dto.setEspecialidadeId(97L);
        when(salas.findById(99L)).thenReturn(Optional.empty());
        when(professores.findById(98L)).thenReturn(Optional.empty());
        when(especialidades.findById(97L)).thenReturn(Optional.empty());
        when(alunos.findAllById(any())).thenReturn(List.of(ana));

        for (Function<AgendamentoDTO, List<String>> v : variantes()) {
            assertThat(v.apply(dto)).contains("Sala não encontrada", "Professor não encontrado",
                    "Especialidade não encontrada", "Um ou mais alunos não foram encontrados");
        }
    }

    @Test
    void todasAsRegrasQuebradasAparecemJuntas() {
        LocalDate sabado = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
        dto.setDataHora(sabado.atTime(10, 0));
        dto.setEspecialidadeId(2L);
        dto.setAlunoIds(Set.of(1L, 2L, 3L, 4L, 5L));
        professor.setStatus(false);
        List<Aluno> turma = new ArrayList<>(List.of(
                aluno(1L, "Ana", false, true), aluno(2L, "Bia", true, true),
                aluno(3L, "Caio", true, false), aluno(4L, "Duda", true, false), aluno(5L, "Eva", true, false)));
        when(alunos.findAllById(any())).thenReturn(turma);
        Ausencia ausencia = new Ausencia();
        ausencia.setDiaSemanaInicio(DiaSemana.SEXTA);
        ausencia.setDiaSemanaFim(DiaSemana.SEGUNDA);
        when(ausencias.findByProfessorId(20L)).thenReturn(List.of(ausencia));

        Agendamento conflito = new Agendamento();
        conflito.setProfessor(professor);
        conflito.setSala(sala);
        when(agendamentos.existsByProfessorIdAndDataHoraExcludingId(eq(20L), any(), isNull())).thenReturn(true);
        when(agendamentos.findByProfessorIdAndDataHoraExcludingId(eq(20L), any(), isNull())).thenReturn(Optional.of(conflito));
        when(agendamentos.existsBySalaIdAndDataHoraExcludingId(eq(10L), any(), isNull())).thenReturn(true);
        when(agendamentos.findBySalaIdAndDataHoraExcludingId(eq(10L), any(), isNull())).thenReturn(Optional.of(conflito));
        when(agendamentos.findAgendamentosByAlunoAndDataHoraExcludingId(any(), any(), any()))
                .thenReturn(List.of(conflito));

        List<String> listando = validator.validarCriacaoListandoErros(dto);
        assertThat(listando).hasSizeGreaterThanOrEqualTo(9);
        assertThat(String.join("|", listando))
                .contains("sábados e domingos").contains("inativo").contains("Camila")
                .contains("Sala Grande").contains("indisponíveis");

        // a versão que não acumula conflitos para no primeiro conflito, mas lista as demais regras
        List<String> criacao = validator.validarCriacao(dto);
        assertThat(criacao).hasSizeGreaterThanOrEqualTo(7);
    }

    @Test
    void conflitosSemDetalheUsamMensagemGenerica() {
        when(agendamentos.existsByProfessorIdAndDataHoraExcludingId(any(), any(), any())).thenReturn(true);
        when(agendamentos.findByProfessorIdAndDataHoraExcludingId(any(), any(), any())).thenReturn(Optional.empty());
        when(agendamentos.existsBySalaIdAndDataHoraExcludingId(any(), any(), any())).thenReturn(true);
        when(agendamentos.findBySalaIdAndDataHoraExcludingId(any(), any(), any())).thenReturn(Optional.empty());

        List<String> erros = new ArrayList<>();
        validator.validarConflitosBasicosAcumulativo(dto, quarta10, List.of(ana), 5L, erros);

        assertThat(erros).containsExactly("O professor já possui um agendamento neste horário.",
                "A sala já está ocupada neste horário.");
    }

    @Test
    void ausenciaPorPeriodoEPorDiasDaSemana() {
        Ausencia periodo = new Ausencia();
        periodo.setDataInicio(quarta10.minusHours(1));
        periodo.setDataFim(quarta10.plusHours(1));
        when(ausencias.findByProfessorId(20L)).thenReturn(List.of(periodo));
        assertThat(validator.validarCriacaoListandoErros(dto)).anyMatch(e -> e.contains("ausente"));

        Ausencia semDados = new Ausencia();
        Ausencia segundaATerca = new Ausencia();
        segundaATerca.setDiaSemanaInicio(DiaSemana.SEGUNDA);
        segundaATerca.setDiaSemanaFim(DiaSemana.TERCA);
        when(ausencias.findByProfessorId(20L)).thenReturn(List.of(semDados, segundaATerca));
        assertThat(validator.validarCriacaoListandoErros(dto)).isEmpty();

        for (DayOfWeek dia : List.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)) {
            dto.setDataHora(LocalDate.now().with(TemporalAdjusters.next(dia)).atTime(10, 0));
            Ausencia tudo = new Ausencia();
            tudo.setDiaSemanaInicio(DiaSemana.SEGUNDA);
            tudo.setDiaSemanaFim(DiaSemana.DOMINGO);
            when(ausencias.findByProfessorId(20L)).thenReturn(List.of(tudo));
            assertThat(validator.validarCriacaoListandoErros(dto)).as(dia.name()).anyMatch(e -> e.contains("ausente"));
        }
    }
}
