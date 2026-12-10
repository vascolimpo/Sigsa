package com.uem.gestaosalas.service;

import com.uem.gestaosalas.dto.AvisoDeslocamentoDTO;
import com.uem.gestaosalas.dto.ProximaAulaDTO;
import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.AulaTerminadaRepository;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/**
 * Único sítio onde se calcula o estado "real" de uma sala, para
 * evitar duplicar esta lógica em vários Controllers (painel,
 * dashboard, ESP32) e arriscarmos ficarem desalinhados entre si.
 *
 * O que ocupa uma sala num dia ("ocupacoes") e a soma de:
 *   - as aulas fixas dessa sala nesse dia da semana, MENOS as que
 *     foram deslocadas para outra sala nessa data;
 *   - as aulas fixas doutras salas deslocadas para ESTA sala nessa data;
 *   - as reservas activas dessa sala nessa data.
 *
 * "Agendada" nunca é gravado na base de dados -- é calculado aqui:
 * se a sala está "Livre" na base de dados mas há algo previsto para
 * agora (e o docente ainda não validou o RFID), o estado real é
 * "Agendada". As reservas SEM disciplina não têm cartão, por isso o
 * estado delas segue só o relógio (Em curso durante o intervalo).
 *
 * Uma sala gravada como "Em curso" cuja aula/reserva já terminou (ou
 * que é de outro dia) já NÃO conta como em curso: o cálculo trata-a
 * como livre, mesmo antes de a tarefa agendada a libertar.
 */
@Service
public class SalaEstadoService {

    private static final DateTimeFormatter HORA_FORMATO = DateTimeFormatter.ofPattern("HH:mm");

    private static final Map<DayOfWeek, DiaSemana> DIA_JAVA_PARA_DIA_SEMANA = Map.of(
            DayOfWeek.MONDAY, DiaSemana.SEGUNDA,
            DayOfWeek.TUESDAY, DiaSemana.TERCA,
            DayOfWeek.WEDNESDAY, DiaSemana.QUARTA,
            DayOfWeek.THURSDAY, DiaSemana.QUINTA,
            DayOfWeek.FRIDAY, DiaSemana.SEXTA,
            DayOfWeek.SATURDAY, DiaSemana.SABADO
    );

    private static final Map<DayOfWeek, String> NOME_DO_DIA = Map.of(
            DayOfWeek.MONDAY, "SEGUNDA",
            DayOfWeek.TUESDAY, "TERCA",
            DayOfWeek.WEDNESDAY, "QUARTA",
            DayOfWeek.THURSDAY, "QUINTA",
            DayOfWeek.FRIDAY, "SEXTA",
            DayOfWeek.SATURDAY, "SABADO",
            DayOfWeek.SUNDAY, "DOMINGO"
    );

    private final HorarioRepository horarioRepository;
    private final DeslocamentoRepository deslocamentoRepository;
    private final ReservaRepository reservaRepository;
    private final AulaTerminadaRepository aulaTerminadaRepository;
    private final int toleranciaReservaMinutos;

    public SalaEstadoService(HorarioRepository horarioRepository,
                             DeslocamentoRepository deslocamentoRepository,
                             ReservaRepository reservaRepository,
                             AulaTerminadaRepository aulaTerminadaRepository,
                             @Value("${reservas.tolerancia-minutos:15}") int toleranciaReservaMinutos) {
        this.horarioRepository = horarioRepository;
        this.deslocamentoRepository = deslocamentoRepository;
        this.reservaRepository = reservaRepository;
        this.aulaTerminadaRepository = aulaTerminadaRepository;
        this.toleranciaReservaMinutos = toleranciaReservaMinutos;
    }

    /** Ids dos horarios (aulas fixas) que o docente ja terminou com o cartao nesse dia. */
    public Set<Integer> aulasTerminadas(LocalDate data) {
        Set<Integer> ids = new HashSet<>();
        for (AulaTerminada a : aulaTerminadaRepository.findByData(data)) {
            ids.add(a.getHorarioId());
        }
        return ids;
    }

    /** Minutos, depois do inicio, em que uma reserva com disciplina espera pelo cartao. */
    public int toleranciaReservaMinutos() {
        return toleranciaReservaMinutos;
    }

    // ------------------------------------------------------------
    // Agenda de uma sala: o que a ocupa, dia a dia
    // ------------------------------------------------------------

    /** Dados de uma sala carregados de uma vez (para nao repetir consultas por dia). */
    private final class Agenda {
        private final List<Horario> horarios;
        private final List<Deslocamento> saidas = new ArrayList<>();
        private final List<Deslocamento> entradas = new ArrayList<>();
        private final List<Reserva> reservas;

        Agenda(Integer salaId, LocalDate desde) {
            this.horarios = horarioRepository.findBySalaId(salaId);
            for (Deslocamento d : deslocamentoRepository
                    .findByDataGreaterThanEqualAndEstado(desde, EstadoDeslocamento.ATIVO)) {
                if (d.getSalaDestino().getId().equals(salaId)) {
                    entradas.add(d);
                }
                if (d.getHorario().getSala().getId().equals(salaId)) {
                    saidas.add(d);
                }
            }
            this.reservas = reservaRepository
                    .findBySalaIdAndDataGreaterThanEqualAndEstado(salaId, desde, EstadoReserva.ATIVA);
        }

        List<Deslocamento> saidasDe(LocalDate data) {
            return saidas.stream().filter(d -> d.getData().equals(data)).toList();
        }

        List<Ocupacao> ocupacoesDe(LocalDate data) {
            List<Ocupacao> resultado = new ArrayList<>();
            DiaSemana dia = DIA_JAVA_PARA_DIA_SEMANA.get(data.getDayOfWeek());
            if (dia != null) {
                for (Horario h : horarios) {
                    boolean deslocada = saidas.stream().anyMatch(d ->
                            d.getData().equals(data) && d.getHorario().getId().equals(h.getId()));
                    if (h.getDiaSemana() == dia && !deslocada) {
                        resultado.add(Ocupacao.aula(h, data, null));
                    }
                }
            }
            for (Deslocamento d : entradas) {
                if (d.getData().equals(data)) {
                    resultado.add(Ocupacao.aula(d.getHorario(), data,
                            d.getHorario().getSala().getIdentificador()));
                }
            }
            for (Reserva r : reservas) {
                if (r.getData().equals(data)) {
                    resultado.add(Ocupacao.reserva(r));
                }
            }
            resultado.sort(Comparator.comparing(Ocupacao::inicio));
            return resultado;
        }
    }

    /** Tudo o que ocupa a sala nessa data, por ordem de hora. */
    public List<Ocupacao> ocupacoes(Integer salaId, LocalDate data) {
        return new Agenda(salaId, data).ocupacoesDe(data);
    }

    /**
     * A primeira ocupacao que se sobrepoe ao intervalo pedido, ou null
     * se a sala estiver livre nesse intervalo. Intervalos que apenas se
     * tocam (um acaba as 10:00, o outro comeca as 10:00) nao conflituam.
     */
    public Ocupacao conflito(Integer salaId, LocalDate data, LocalTime inicio, LocalTime fim) {
        return ocupacoes(salaId, data).stream()
                .filter(o -> inicio.isBefore(o.fim()) && fim.isAfter(o.inicio()))
                .findFirst()
                .orElse(null);
    }

    /** Todas as ocupacoes que se sobrepoem ao intervalo pedido, por ordem de hora. */
    public List<Ocupacao> conflitos(Integer salaId, LocalDate data, LocalTime inicio, LocalTime fim) {
        return ocupacoes(salaId, data).stream()
                .filter(o -> inicio.isBefore(o.fim()) && fim.isAfter(o.inicio()))
                .toList();
    }

    // ------------------------------------------------------------
    // Estado actual
    // ------------------------------------------------------------

    public EstadoCalculado calcular(EstadoSala estadoSala) {
        return calcular(estadoSala, LocalDateTime.now());
    }

    /**
     * Devolve o estado calculado da sala (EM_CURSO / AGENDADA / LIVRE)
     * e, quando aplicável, a ocupacao (aula ou reserva) associada.
     */
    public EstadoCalculado calcular(EstadoSala estadoSala, LocalDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        LocalTime hora = agora.toLocalTime();
        List<Ocupacao> doDia = new Agenda(estadoSala.getSalaId(), hoje).ocupacoesDe(hoje);

        // 1. Gravada como EM_CURSO (alguem passou o cartao) e ainda dentro do tempo
        if (estadoSala.getEstado() == EstadoOcupacao.EM_CURSO) {
            Horario h = estadoSala.getHorarioAtual();
            if (h != null && !horarioExpirou(h, agora)) {
                Ocupacao oc = doDia.stream()
                        .filter(o -> o.horario() != null && o.horario().getId().equals(h.getId()))
                        .findFirst()
                        .orElse(Ocupacao.aula(h, hoje, null));
                return new EstadoCalculado(EstadoOcupacao.EM_CURSO, oc, estadoSala.getDocenteAtual());
            }
            Reserva r = estadoSala.getReservaAtual();
            if (r != null && !reservaExpirou(r, agora)) {
                return new EstadoCalculado(EstadoOcupacao.EM_CURSO, Ocupacao.reserva(r), estadoSala.getDocenteAtual());
            }
        }

        // 2. Algo previsto para agora (uma aula que o docente ja terminou com o cartao nao conta)
        Set<Integer> terminadas = aulasTerminadas(hoje);
        for (Ocupacao o : doDia) {
            if (hora.isBefore(o.inicio()) || hora.isAfter(o.fim())) {
                continue;
            }
            if (o.horario() != null && terminadas.contains(o.horario().getId())) {
                continue;
            }
            if (o.reserva() == null) {
                return new EstadoCalculado(EstadoOcupacao.AGENDADA, o, null);
            }
            Reserva r = o.reserva();
            if (r.getDisciplina() == null) {
                // sem cartao: o estado segue so a hora
                return new EstadoCalculado(EstadoOcupacao.EM_CURSO, o, null);
            }
            if (r.getIniciadaEm() == null && !hora.isAfter(r.getHoraInicio().plusMinutes(toleranciaReservaMinutos))) {
                return new EstadoCalculado(EstadoOcupacao.AGENDADA, o, null);
            }
            // reserva ja iniciada e terminada, ou nao usada: nao ocupa
        }

        return new EstadoCalculado(EstadoOcupacao.LIVRE, null, null);
    }

    /**
     * True se a sala esta gravada como EM_CURSO mas essa aula/reserva
     * ja nao esta a decorrer: terminou, e de outro dia, ou deixou de
     * existir. Estas salas devem ser libertadas.
     */
    public boolean aulaExpirada(EstadoSala estadoSala, LocalDateTime agora) {
        if (estadoSala.getEstado() != EstadoOcupacao.EM_CURSO) {
            return false;
        }
        Horario h = estadoSala.getHorarioAtual();
        if (h != null) {
            return horarioExpirou(h, agora);
        }
        Reserva r = estadoSala.getReservaAtual();
        if (r != null) {
            return reservaExpirou(r, agora);
        }
        return true;
    }

    private boolean horarioExpirou(Horario horario, LocalDateTime agora) {
        DiaSemana hoje = DIA_JAVA_PARA_DIA_SEMANA.get(agora.getDayOfWeek());
        return hoje != horario.getDiaSemana() || agora.toLocalTime().isAfter(horario.getHoraFim());
    }

    private boolean reservaExpirou(Reserva reserva, LocalDateTime agora) {
        return !reserva.getData().equals(agora.toLocalDate())
                || agora.toLocalTime().isAfter(reserva.getHoraFim());
    }

    /**
     * True se a reserva tem disciplina, ninguem a iniciou, e ja passou
     * o tempo de tolerancia: deve ser marcada como "nao usada".
     */
    public boolean reservaNaoUsada(Reserva reserva, LocalDateTime agora) {
        if (reserva.getDisciplina() == null || reserva.getIniciadaEm() != null
                || reserva.getEstado() != EstadoReserva.ATIVA) {
            return false;
        }
        LocalDate hoje = agora.toLocalDate();
        if (reserva.getData().isBefore(hoje)) {
            return true;
        }
        return reserva.getData().equals(hoje)
                && agora.toLocalTime().isAfter(reserva.getHoraInicio().plusMinutes(toleranciaReservaMinutos));
    }

    // ------------------------------------------------------------
    // Quem pode controlar e como mostrar os docentes
    // ------------------------------------------------------------

    /**
     * Um docente pode controlar (iniciar/terminar) uma aula se for o
     * docente do horario OU um dos docentes da disciplina.
     */
    public boolean docentePodeControlar(Docente docente, Horario horario) {
        if (docente == null || horario == null) {
            return false;
        }
        if (horario.getDocente() != null && horario.getDocente().getId().equals(docente.getId())) {
            return true;
        }
        return horario.getDisciplina().getDocentesOrdenados().stream()
                .anyMatch(d -> d.getId().equals(docente.getId()));
    }

    /** Numa reserva, so controlam os docentes da disciplina (sem disciplina, ninguem: nao ha cartao). */
    public boolean docentePodeControlar(Docente docente, Reserva reserva) {
        if (docente == null || reserva == null || reserva.getDisciplina() == null) {
            return false;
        }
        return reserva.getDisciplina().getDocentesOrdenados().stream()
                .anyMatch(d -> d.getId().equals(docente.getId()));
    }

    public boolean docentePodeControlar(Docente docente, Ocupacao ocupacao) {
        if (ocupacao == null) {
            return false;
        }
        return ocupacao.horario() != null
                ? docentePodeControlar(docente, ocupacao.horario())
                : docentePodeControlar(docente, ocupacao.reserva());
    }

    /** "Regente / Assistente / Assistente" (o regente primeiro). */
    public String nomesDocentes(Horario horario) {
        Set<String> nomes = new LinkedHashSet<>();
        horario.getDisciplina().getDocentesOrdenados().stream()
                .map(Docente::getNome)
                .forEach(nomes::add);
        // horarios antigos, cujo docente ainda nao foi associado a disciplina
        nomes.add(horario.getDocente().getNome());
        return String.join(" / ", nomes);
    }

    /** Docentes de uma aula ou de uma reserva com disciplina; null numa reserva sem disciplina. */
    public String nomesDocentes(Ocupacao ocupacao) {
        if (ocupacao.horario() != null) {
            return nomesDocentes(ocupacao.horario());
        }
        Disciplina d = ocupacao.reserva().getDisciplina();
        if (d == null || d.getDocentesOrdenados().isEmpty()) {
            return null;
        }
        return String.join(" / ", d.getDocentesOrdenados().stream().map(Docente::getNome).toList());
    }

    /**
     * O que mostrar como "docente" no painel e no display: se a aula
     * esta em curso e sabemos quem a iniciou, so essa pessoa; senao,
     * todos os docentes (qualquer um pode iniciar).
     */
    public String docentesParaMostrar(EstadoCalculado calculado) {
        if (calculado.ocupacao() == null) {
            return null;
        }
        if (calculado.estado() == EstadoOcupacao.EM_CURSO && calculado.docenteAtual() != null) {
            return calculado.docenteAtual().getNome();
        }
        return nomesDocentes(calculado.ocupacao());
    }

    // ------------------------------------------------------------
    // Tempo restante, proxima ocupacao e avisos de deslocamento
    // ------------------------------------------------------------

    /** Minutos que faltam para o fim da ocupacao (0 se ja passou); null sem ocupacao. */
    public Integer minutosRestantes(Ocupacao ocupacao, LocalDateTime agora) {
        if (ocupacao == null) {
            return null;
        }
        long minutos = Duration.between(agora.toLocalTime(), ocupacao.fim()).toMinutes();
        return (int) Math.max(0, minutos);
    }

    /**
     * A proxima ocupacao desta sala (aula ou reserva): a primeira de
     * hoje que ainda nao comecou; se hoje ja nao houver mais nenhuma,
     * a primeira do proximo dia com algo (olha ate 7 dias a frente).
     * Null se nao houver nada.
     */
    public ProximaAulaDTO proximaAula(Integer salaId, LocalDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        LocalTime hora = agora.toLocalTime();
        Agenda agenda = new Agenda(salaId, hoje);

        for (int i = 0; i <= 7; i++) {
            LocalDate dia = hoje.plusDays(i);
            for (Ocupacao o : agenda.ocupacoesDe(dia)) {
                if (i == 0 && !o.inicio().isAfter(hora)) {
                    continue;
                }
                return paraDTO(o, i == 0);
            }
        }
        return null;
    }

    /** Aulas desta sala deslocadas para outra sala hoje e que ainda nao terminaram. */
    public List<AvisoDeslocamentoDTO> avisosDeslocamento(Integer salaId, LocalDateTime agora) {
        LocalDate hoje = agora.toLocalDate();
        LocalTime hora = agora.toLocalTime();
        return new Agenda(salaId, hoje).saidasDe(hoje).stream()
                .filter(d -> !hora.isAfter(d.getHorario().getHoraFim()))
                .sorted(Comparator.comparing(d -> d.getHorario().getHoraInicio()))
                .map(d -> new AvisoDeslocamentoDTO(
                        d.getHorario().getDisciplina().getNome(),
                        d.getHorario().getSiglasCursos(),
                        d.getHorario().getNivel(),
                        d.getHorario().getHoraInicio().format(HORA_FORMATO),
                        d.getHorario().getHoraFim().format(HORA_FORMATO),
                        d.getSalaDestino().getIdentificador(),
                        d.getMotivo()))
                .toList();
    }

    private ProximaAulaDTO paraDTO(Ocupacao o, boolean hoje) {
        Horario h = o.horario();
        String docentes = nomesDocentes(o);
        return new ProximaAulaDTO(
                hoje,
                NOME_DO_DIA.get(o.data().getDayOfWeek()),
                o.titulo(),
                docentes,
                h != null ? h.getSiglasCursos() : null,
                h != null ? h.getNivel() : null,
                o.inicio().format(HORA_FORMATO),
                o.fim().format(HORA_FORMATO),
                o.tipo(),
                o.data().toString(),
                o.deslocadaDe()
        );
    }

    /**
     * "ocupacao" e a aula ou reserva em causa (null quando a sala esta livre).
     * horario() devolve o horario fixo, ou null se for uma reserva.
     */
    public record EstadoCalculado(EstadoOcupacao estado, Ocupacao ocupacao, Docente docenteAtual) {
        public Horario horario() {
            return ocupacao != null ? ocupacao.horario() : null;
        }
    }
}
