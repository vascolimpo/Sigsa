package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Regras de negocio das reservas de sala e dos deslocamentos de aulas.
 * Todas as operacoes que gravam bloqueiam primeiro a(s) linha(s) de
 * estado da(s) sala(s) envolvida(s), para que dois administradores (ou
 * um administrador e um toque de cartao) nao criem sobreposicoes ao
 * mesmo tempo. As falhas sao RegraNegocioException, com a mensagem
 * pronta a mostrar ao administrador.
 */
@Service
public class ReservaService {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private static final Map<java.time.DayOfWeek, String> DIA_EXTENSO = Map.of(
            java.time.DayOfWeek.MONDAY, "segunda-feira",
            java.time.DayOfWeek.TUESDAY, "terça-feira",
            java.time.DayOfWeek.WEDNESDAY, "quarta-feira",
            java.time.DayOfWeek.THURSDAY, "quinta-feira",
            java.time.DayOfWeek.FRIDAY, "sexta-feira",
            java.time.DayOfWeek.SATURDAY, "sábado",
            java.time.DayOfWeek.SUNDAY, "domingo"
    );

    private final SalaRepository salaRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final HorarioRepository horarioRepository;
    private final EstadoSalaRepository estadoSalaRepository;
    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;
    private final SalaEstadoService salaEstadoService;

    public ReservaService(SalaRepository salaRepository,
                          DisciplinaRepository disciplinaRepository,
                          HorarioRepository horarioRepository,
                          EstadoSalaRepository estadoSalaRepository,
                          ReservaRepository reservaRepository,
                          DeslocamentoRepository deslocamentoRepository,
                          SalaEstadoService salaEstadoService) {
        this.salaRepository = salaRepository;
        this.disciplinaRepository = disciplinaRepository;
        this.horarioRepository = horarioRepository;
        this.estadoSalaRepository = estadoSalaRepository;
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
        this.salaEstadoService = salaEstadoService;
    }

    // ------------------------------------------------------------
    // Reservas
    // ------------------------------------------------------------

    /** Reserva sem deslocar nada: se houver aulas no caminho, lanca ConflitoComAulasException. */
    @Transactional
    public Reserva criarReserva(Integer salaId, LocalDate data, LocalTime inicio, LocalTime fim,
                                String titulo, Integer disciplinaId, String utilizador, LocalDateTime agora) {
        return criarReserva(salaId, data, inicio, fim, titulo, disciplinaId, Map.of(), utilizador, agora);
    }

    /**
     * Cria a reserva. Se a sala tiver aulas fixas nesse intervalo:
     *  - sem "destinos": lanca ConflitoComAulasException com as aulas e as salas livres;
     *  - com "destinos" (horarioId -> salaId): desloca essas aulas e cria a reserva, tudo
     *    ou nada na mesma transaccao.
     * Reservas, aulas ja deslocadas para esta sala e aulas ja iniciadas nao se deslocam:
     * a reserva e recusada com a razao.
     */
    @Transactional
    public Reserva criarReserva(Integer salaId, LocalDate data, LocalTime inicio, LocalTime fim,
                                String titulo, Integer disciplinaId, Map<Integer, Integer> destinos,
                                String utilizador, LocalDateTime agora) {
        return criarReserva(salaId, data, inicio, fim, titulo, disciplinaId, destinos, false, utilizador, agora);
    }

    /**
     * Como acima. Se alguma aula for para uma sala com menos lugares do que a atual e
     * "aceitarCapacidadeInferior" for falso, lanca CapacidadeInferiorException (nada e gravado).
     */
    @Transactional
    public Reserva criarReserva(Integer salaId, LocalDate data, LocalTime inicio, LocalTime fim,
                                String titulo, Integer disciplinaId, Map<Integer, Integer> destinos,
                                boolean aceitarCapacidadeInferior, String utilizador, LocalDateTime agora) {
        if (salaId == null) {
            throw new RegraNegocioException("Escolha a sala.");
        }
        if (data == null || inicio == null || fim == null) {
            throw new RegraNegocioException("Indique a data, a hora de início e a hora de fim.");
        }
        String ocasiao = titulo == null ? "" : titulo.trim();
        if (ocasiao.isEmpty()) {
            throw new RegraNegocioException("Indique a ocasião (o que vai acontecer na sala).");
        }
        if (ocasiao.length() > 150) {
            throw new RegraNegocioException("A ocasião pode ter no máximo 150 caracteres.");
        }
        if (!fim.isAfter(inicio)) {
            throw new RegraNegocioException("A hora de fim deve ser depois da hora de início.");
        }
        verificarNaoPassou(data, fim, agora);

        Sala sala = salaRepository.findById(salaId)
                .orElseThrow(() -> new RegraNegocioException("A sala escolhida não existe."));
        Disciplina disciplina = null;
        if (disciplinaId != null) {
            disciplina = disciplinaRepository.findById(disciplinaId)
                    .orElseThrow(() -> new RegraNegocioException("A disciplina escolhida não existe."));
        }

        Map<Integer, Integer> escolhas = destinos == null ? Map.of() : destinos;
        List<Integer> aBloquear = new ArrayList<>();
        aBloquear.add(salaId);
        aBloquear.addAll(escolhas.values());
        bloquear(aBloquear.toArray(new Integer[0]));

        List<Ocupacao> conflitos = salaEstadoService.conflitos(salaId, data, inicio, fim);
        List<Deslocamento> criados = new ArrayList<>();
        if (!conflitos.isEmpty()) {
            for (Ocupacao o : conflitos) {
                String impedimento = impedimentoDeDeslocar(o, data, agora);
                if (impedimento != null) {
                    throw new RegraNegocioException("A sala " + sala.getIdentificador()
                            + " está ocupada nesse intervalo: " + descrever(o) + ". " + impedimento);
                }
            }
            boolean faltaEscolha = conflitos.stream()
                    .anyMatch(o -> escolhas.get(o.horario().getId()) == null);
            if (faltaEscolha) {
                int n = conflitos.size();
                throw new ConflitoComAulasException("A sala " + sala.getIdentificador() + " tem "
                        + n + (n == 1 ? " aula" : " aulas") + " nesse intervalo.",
                        planear(sala, data, conflitos));
            }
            Map<Integer, Sala> salasDestino = new java.util.LinkedHashMap<>();
            List<AvisoCapacidade> avisos = new ArrayList<>();
            for (Ocupacao o : conflitos) {
                Sala destino = salaRepository.findById(escolhas.get(o.horario().getId()))
                        .orElseThrow(() -> new RegraNegocioException("A sala de destino não existe."));
                salasDestino.put(o.horario().getId(), destino);
                AvisoCapacidade aviso = avisoCapacidade(o.horario(), destino);
                if (aviso != null) {
                    avisos.add(aviso);
                }
            }
            if (!avisos.isEmpty() && !aceitarCapacidadeInferior) {
                List<AulaAfectada> plano;
                try {
                    plano = planear(sala, data, conflitos);
                } catch (RegraNegocioException e) {
                    plano = List.of();
                }
                throw new CapacidadeInferiorException(avisos.size() == 1
                        ? avisos.get(0).texto()
                        : "Algumas salas escolhidas têm menos lugares do que as salas atuais.", avisos, plano);
            }
            String motivo = "Sala reservada: " + ocasiao;
            for (Ocupacao o : conflitos) {
                criados.add(deslocarInterno(o.horario(), data, salasDestino.get(o.horario().getId()),
                        motivo, utilizador, agora));
            }
            Ocupacao resto = salaEstadoService.conflito(salaId, data, inicio, fim);
            if (resto != null) {
                throw new RegraNegocioException("A sala " + sala.getIdentificador()
                        + " continua ocupada nesse intervalo: " + descrever(resto) + ".");
            }
        }

        Reserva reserva = new Reserva();
        reserva.setSala(sala);
        reserva.setData(data);
        reserva.setHoraInicio(inicio);
        reserva.setHoraFim(fim);
        reserva.setTitulo(ocasiao);
        reserva.setDisciplina(disciplina);
        reserva.setEstado(EstadoReserva.ATIVA);
        reserva.setCriadaPor(utilizador);
        Reserva guardada = reservaRepository.save(reserva);
        for (Deslocamento d : criados) {
            d.setReservaOrigem(guardada);
            deslocamentoRepository.save(d);
        }
        return guardada;
    }

    /** Aulas ainda deslocadas por causa desta reserva (as que se podem devolver ao cancelar). */
    public List<Deslocamento> aulasDevolviveis(Integer reservaId) {
        return deslocamentoRepository.findByReservaOrigemIdAndEstado(reservaId, EstadoDeslocamento.ATIVO);
    }

    @Transactional
    public void cancelarReserva(Integer id, LocalDateTime agora) {
        cancelarReserva(id, List.of(), agora);
    }

    /**
     * Cancela a reserva e, se pedido, devolve as aulas indicadas (ids de deslocamentos)
     * a sala original. Uma aula so volta se a sala original estiver livre e a aula
     * ainda nao tiver comecado: as que nao puderem voltar ficam no resultado, com a razao.
     */
    @Transactional
    public ResultadoCancelamento cancelarReserva(Integer id, Collection<Integer> devolver, LocalDateTime agora) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("A reserva não existe."));
        if (reserva.getEstado() != EstadoReserva.ATIVA) {
            throw new RegraNegocioException("Esta reserva já não está activa.");
        }
        if (reserva.getData().isBefore(agora.toLocalDate())
                || (reserva.getData().equals(agora.toLocalDate()) && reserva.getHoraFim().isBefore(agora.toLocalTime()))) {
            throw new RegraNegocioException("Esta reserva já terminou e não pode ser cancelada.");
        }

        Set<Integer> pedidos = devolver == null ? Set.of() : new HashSet<>(devolver);
        List<Deslocamento> aDevolver = pedidos.isEmpty() ? List.of()
                : aulasDevolviveis(id).stream().filter(d -> pedidos.contains(d.getId())).toList();

        List<Integer> aBloquear = new ArrayList<>();
        aBloquear.add(reserva.getSala().getId());
        for (Deslocamento d : aDevolver) {
            aBloquear.add(d.getSalaDestino().getId());
        }
        bloquear(aBloquear.toArray(new Integer[0]));

        reserva.setEstado(EstadoReserva.CANCELADA);
        reservaRepository.save(reserva);

        // Se estava a decorrer, liberta a sala
        estadoSalaRepository.findById(reserva.getSala().getId()).ifPresent(estado -> {
            if (estado.getReservaAtual() != null && estado.getReservaAtual().getId().equals(reserva.getId())) {
                estado.libertar();
                estadoSalaRepository.save(estado);
            }
        });

        int devolvidas = 0;
        List<String> naoDevolvidas = new ArrayList<>();
        for (Deslocamento d : aDevolver) {
            try {
                anularInterno(d, agora);
                devolvidas++;
            } catch (RegraNegocioException e) {
                naoDevolvidas.add(d.getHorario().getDisciplina().getNome() + ": " + e.getMessage());
            }
        }
        return new ResultadoCancelamento(devolvidas, naoDevolvidas);
    }

    // ------------------------------------------------------------
    // Deslocamentos
    // ------------------------------------------------------------

    @Transactional
    public Deslocamento deslocar(Integer horarioId, LocalDate data, Integer salaDestinoId,
                                 String motivo, String utilizador, LocalDateTime agora) {
        return deslocar(horarioId, data, salaDestinoId, motivo, false, utilizador, agora);
    }

    /**
     * Desloca uma aula. Se a sala de destino tiver menos lugares do que a atual e
     * "aceitarCapacidadeInferior" for falso, lanca CapacidadeInferiorException.
     */
    @Transactional
    public Deslocamento deslocar(Integer horarioId, LocalDate data, Integer salaDestinoId,
                                 String motivo, boolean aceitarCapacidadeInferior,
                                 String utilizador, LocalDateTime agora) {
        if (horarioId == null || data == null || salaDestinoId == null) {
            throw new RegraNegocioException("Escolha a aula, a data e a sala de destino.");
        }
        Horario horario = horarioRepository.findById(horarioId)
                .orElseThrow(() -> new RegraNegocioException("A aula escolhida não existe."));
        Sala destino = salaRepository.findById(salaDestinoId)
                .orElseThrow(() -> new RegraNegocioException("A sala de destino não existe."));
        String razao = motivo == null ? null : motivo.trim();
        if (razao != null && razao.length() > 200) {
            throw new RegraNegocioException("O motivo pode ter no máximo 200 caracteres.");
        }

        bloquear(horario.getSala().getId(), destino.getId());
        Deslocamento criado = deslocarInterno(horario, data, destino, razao, utilizador, agora,
                aceitarCapacidadeInferior);
        return criado;
    }

    /** Valida e grava um deslocamento. As salas ja tem de estar bloqueadas pelo chamador. */
    private Deslocamento deslocarInterno(Horario horario, LocalDate data, Sala destino,
                                         String motivo, String utilizador, LocalDateTime agora) {
        return deslocarInterno(horario, data, destino, motivo, utilizador, agora, true);
    }

    private Deslocamento deslocarInterno(Horario horario, LocalDate data, Sala destino,
                                         String motivo, String utilizador, LocalDateTime agora,
                                         boolean aceitarCapacidadeInferior) {
        DiaSemana diaDaData = diaSemanaDe(data);
        if (diaDaData != horario.getDiaSemana()) {
            throw new RegraNegocioException("Esta aula é de " + diaExtenso(horario.getDiaSemana())
                    + ". A data escolhida é " + DIA_EXTENSO.get(data.getDayOfWeek()) + ".");
        }
        if (destino.getId().equals(horario.getSala().getId())) {
            throw new RegraNegocioException("A sala de destino é a própria sala da aula.");
        }
        verificarNaoPassou(data, horario.getHoraFim(), agora);
        if (data.equals(agora.toLocalDate()) && !agora.toLocalTime().isBefore(horario.getHoraInicio())) {
            throw new RegraNegocioException("A aula já começou. Só se pode deslocar antes da hora de início.");
        }
        String razao = motivo == null || motivo.isBlank() ? null : motivo.trim();

        if (!deslocamentoRepository.findByHorarioIdAndDataAndEstado(horario.getId(), data, EstadoDeslocamento.ATIVO).isEmpty()) {
            throw new RegraNegocioException("Esta aula já está deslocada nessa data. Anule primeiro o deslocamento existente.");
        }

        Ocupacao conflito = salaEstadoService.conflito(destino.getId(), data, horario.getHoraInicio(), horario.getHoraFim());
        if (conflito != null) {
            throw new RegraNegocioException("A sala " + destino.getIdentificador()
                    + " está ocupada nesse intervalo: " + descrever(conflito) + ".");
        }

        if (!aceitarCapacidadeInferior) {
            AvisoCapacidade aviso = avisoCapacidade(horario, destino);
            if (aviso != null) {
                throw new CapacidadeInferiorException(aviso.texto(), List.of(aviso), List.of());
            }
        }

        Deslocamento deslocamento = new Deslocamento();
        deslocamento.setHorario(horario);
        deslocamento.setData(data);
        deslocamento.setSalaDestino(destino);
        deslocamento.setMotivo(razao);
        deslocamento.setEstado(EstadoDeslocamento.ATIVO);
        deslocamento.setCriadoPor(utilizador);
        return deslocamentoRepository.save(deslocamento);
    }

    @Transactional
    public void anularDeslocamento(Integer id, LocalDateTime agora) {
        Deslocamento d = deslocamentoRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("O deslocamento não existe."));
        if (d.getEstado() != EstadoDeslocamento.ATIVO) {
            throw new RegraNegocioException("Este deslocamento já foi anulado.");
        }
        bloquear(d.getHorario().getSala().getId(), d.getSalaDestino().getId());
        anularInterno(d, agora);
    }

    /** Anula um deslocamento activo. As salas ja tem de estar bloqueadas pelo chamador. */
    private void anularInterno(Deslocamento d, LocalDateTime agora) {
        Horario horario = d.getHorario();
        verificarNaoPassou(d.getData(), horario.getHoraFim(), agora);

        Integer origemId = horario.getSala().getId();
        Integer destinoId = d.getSalaDestino().getId();

        // A aula ja foi iniciada na sala de destino?
        boolean iniciada = estadoSalaRepository.findById(destinoId)
                .map(e -> e.getHorarioAtual() != null && e.getHorarioAtual().getId().equals(horario.getId()))
                .orElse(false);
        if (iniciada) {
            throw new RegraNegocioException("A aula já começou na sala de destino. Já não é possível anular.");
        }

        // Entretanto a sala original pode ter sido reservada nesse intervalo.
        // O deslocamento ainda esta activo, por isso a aula nao conta la.
        Ocupacao conflito = salaEstadoService.conflito(origemId, d.getData(), horario.getHoraInicio(), horario.getHoraFim());
        if (conflito != null) {
            throw new RegraNegocioException("A sala original (" + horario.getSala().getIdentificador()
                    + ") já foi ocupada nesse intervalo: " + descrever(conflito)
                    + ". Resolva isso primeiro.");
        }

        d.setEstado(EstadoDeslocamento.CANCELADO);
        deslocamentoRepository.save(d);
    }

    // ------------------------------------------------------------
    // Planeamento: para onde levar as aulas que estorvam uma reserva
    // ------------------------------------------------------------

    private List<AulaAfectada> planear(Sala salaReserva, LocalDate data, List<Ocupacao> conflitos) {
        List<Sala> todas = new ArrayList<>(salaRepository.findAll());
        todas.sort(Comparator.comparing(Sala::getId));
        int capacidadeOriginal = capacidade(salaReserva);
        // salas ja prometidas a outras aulas deste plano, com o intervalo
        List<Object[]> atribuidas = new ArrayList<>();

        List<AulaAfectada> plano = new ArrayList<>();
        for (Ocupacao o : conflitos) {
            Horario h = o.horario();
            List<Sala> livres = new ArrayList<>();
            for (Sala s : todas) {
                if (s.getId().equals(salaReserva.getId())) {
                    continue;
                }
                if (salaEstadoService.conflito(s.getId(), data, h.getHoraInicio(), h.getHoraFim()) == null) {
                    livres.add(s);
                }
            }
            if (livres.isEmpty()) {
                throw new RegraNegocioException("Não há nenhuma sala livre para a aula de "
                        + h.getDisciplina().getNome() + " (" + h.getHoraInicio().format(HORA) + "–"
                        + h.getHoraFim().format(HORA) + ") nessa data. Escolha outro horário para a reserva.");
            }
            Sala sugerida = sugerir(livres, atribuidas, h, capacidadeOriginal);
            if (sugerida != null) {
                atribuidas.add(new Object[]{sugerida.getId(), h.getHoraInicio(), h.getHoraFim()});
            }
            carregarParaPagina(h);
            plano.add(new AulaAfectada(h, livres, sugerida != null ? sugerida : livres.get(0)));
        }
        return plano;
    }

    /**
     * O plano segue numa excepcao: o Spring faz rollback e desliga as entidades da sessao,
     * por isso tudo o que a pagina vai mostrar da aula tem de ser lido agora.
     */
    private void carregarParaPagina(Horario h) {
        h.getDisciplina().getNome();
        h.getSiglasCursos();
        h.getSala().getIdentificador();
        h.getSala().getCapacidade();
    }

    /** Sala livre de capacidade mais proxima (>= a original; senao a maior), sem colidir com as ja prometidas. */
    private Sala sugerir(List<Sala> livres, List<Object[]> atribuidas, Horario h, int capacidadeOriginal) {
        List<Sala> candidatas = livres.stream().filter(s -> atribuidas.stream().noneMatch(a ->
                a[0].equals(s.getId())
                        && h.getHoraInicio().isBefore((LocalTime) a[2]) && h.getHoraFim().isAfter((LocalTime) a[1]))).toList();
        if (candidatas.isEmpty()) {
            return null;
        }
        return candidatas.stream().filter(s -> capacidade(s) >= capacidadeOriginal)
                .min(Comparator.comparingInt(ReservaService::capacidade).thenComparing(Sala::getId))
                .orElseGet(() -> candidatas.stream()
                        .max(Comparator.comparingInt(ReservaService::capacidade).thenComparing(Sala::getId, Comparator.reverseOrder()))
                        .orElse(null));
    }

    /** Aviso se o destino tem menos lugares do que a sala atual da aula (so quando ambas tem capacidade). */
    private AvisoCapacidade avisoCapacidade(Horario horario, Sala destino) {
        Sala origem = horario.getSala();
        if (origem.getCapacidade() == null || destino.getCapacidade() == null
                || destino.getCapacidade() >= origem.getCapacidade()) {
            return null;
        }
        return new AvisoCapacidade(horario.getDisciplina().getNome(), origem.getIdentificador(),
                origem.getCapacidade(), destino.getIdentificador(), destino.getCapacidade());
    }

    private static int capacidade(Sala s) {
        return s.getCapacidade() == null ? 0 : s.getCapacidade();
    }

    /** Porque e que esta ocupacao nao pode ser deslocada (null se pode). */
    private String impedimentoDeDeslocar(Ocupacao o, LocalDate data, LocalDateTime agora) {
        if (!o.ehAula()) {
            return "Uma reserva não se desloca: cancele-a primeiro ou escolha outro horário.";
        }
        if (o.deslocadaDe() != null) {
            return "Essa aula já foi deslocada para esta sala nesse dia: anule primeiro esse deslocamento.";
        }
        if (data.equals(agora.toLocalDate()) && !agora.toLocalTime().isBefore(o.inicio())) {
            return "A aula já começou e já não pode ser deslocada.";
        }
        return null;
    }

    // ------------------------------------------------------------
    // Auxiliares
    // ------------------------------------------------------------

    private void verificarNaoPassou(LocalDate data, LocalTime fim, LocalDateTime agora) {
        if (data.isBefore(agora.toLocalDate())) {
            throw new RegraNegocioException("Essa data já passou.");
        }
        if (data.equals(agora.toLocalDate()) && !fim.isAfter(agora.toLocalTime())) {
            throw new RegraNegocioException("Esse intervalo já terminou.");
        }
    }

    /** Bloqueia o estado das salas (sempre pela ordem do ID, para evitar bloqueios cruzados). */
    private void bloquear(Integer... salaIds) {
        java.util.Arrays.stream(salaIds).filter(java.util.Objects::nonNull).distinct().sorted()
                .forEach(id -> estadoSalaRepository.findByIdParaActualizar(id));
    }

    private String descrever(Ocupacao o) {
        String intervalo = o.inicio().format(HORA) + "–" + o.fim().format(HORA);
        if (o.horario() != null) {
            Horario h = o.horario();
            String deslocada = o.deslocadaDe() != null ? ", deslocada de " + o.deslocadaDe() : "";
            return "aula de " + h.getDisciplina().getNome() + " (" + h.getSiglasCursos()
                    + " " + h.getNivel() + "º ano, " + intervalo + deslocada + ")";
        }
        return "reserva «" + o.reserva().getTitulo() + "» (" + intervalo + ")";
    }

    private DiaSemana diaSemanaDe(LocalDate data) {
        return switch (data.getDayOfWeek()) {
            case MONDAY -> DiaSemana.SEGUNDA;
            case TUESDAY -> DiaSemana.TERCA;
            case WEDNESDAY -> DiaSemana.QUARTA;
            case THURSDAY -> DiaSemana.QUINTA;
            case FRIDAY -> DiaSemana.SEXTA;
            case SATURDAY -> DiaSemana.SABADO;
            case SUNDAY -> null;
        };
    }

    private String diaExtenso(DiaSemana dia) {
        return switch (dia) {
            case SEGUNDA -> "segunda-feira";
            case TERCA -> "terça-feira";
            case QUARTA -> "quarta-feira";
            case QUINTA -> "quinta-feira";
            case SEXTA -> "sexta-feira";
            case SABADO -> "sábado";
        };
    }
}
