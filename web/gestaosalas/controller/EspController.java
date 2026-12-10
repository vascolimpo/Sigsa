package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.EstadoAtualDTO;
import com.uem.gestaosalas.dto.RfidRequestDTO;
import com.uem.gestaosalas.dto.RfidResponseDTO;
import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.*;
import com.uem.gestaosalas.service.Ocupacao;
import com.uem.gestaosalas.service.SalaEstadoService;
import com.uem.gestaosalas.util.UidRfid;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Rotas consumidas directamente pelo ESP32 (não pelo navegador),
 * por isso ficam marcadas como publicas no SecurityConfig -- o
 * dispositivo nao tem forma de fazer login interactivo.
 */
@RestController
@RequestMapping("/api/esp32")
public class EspController {

    private static final DateTimeFormatter HORA_FORMATO = DateTimeFormatter.ofPattern("HH:mm");

    private final EstadoSalaRepository estadoSalaRepository;
    private final DocenteRepository docenteRepository;
    private final ReservaRepository reservaRepository;
    private final SalaEstadoService salaEstadoService;
    private final AulaTerminadaRepository aulaTerminadaRepository;

    public EspController(EstadoSalaRepository estadoSalaRepository,
                          DocenteRepository docenteRepository,
                          ReservaRepository reservaRepository,
                          SalaEstadoService salaEstadoService,
                          AulaTerminadaRepository aulaTerminadaRepository) {
        this.estadoSalaRepository = estadoSalaRepository;
        this.docenteRepository = docenteRepository;
        this.reservaRepository = reservaRepository;
        this.salaEstadoService = salaEstadoService;
        this.aulaTerminadaRepository = aulaTerminadaRepository;
    }

    // O ESP32 consulta isto periodicamente para saber o estado actual
    // da SUA sala -- usa exactamente o mesmo cálculo (LIVRE / AGENDADA
    // / EM_CURSO) que o painel web usa, através do SalaEstadoService
    // partilhado. Alem do estado, devolve quantos minutos faltam para
    // o fim da aula e a PROXIMA aula da sala, para o display poder
    // mostra-la (por exemplo quando a aula actual esta a acabar).
    @GetMapping("/{salaId}/estado")
    public EstadoAtualDTO estadoAtual(@PathVariable Integer salaId) {
        EstadoSala estadoSala = estadoSalaRepository.findById(salaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sala não encontrada: " + salaId));

        LocalDateTime agora = LocalDateTime.now();
        SalaEstadoService.EstadoCalculado calculado = salaEstadoService.calcular(estadoSala, agora);
        Ocupacao o = calculado.ocupacao();
        Horario h = calculado.horario();

        return new EstadoAtualDTO(
                calculado.estado().name(),
                o != null ? o.tipo() : null,
                o != null ? o.titulo() : null,
                salaEstadoService.docentesParaMostrar(calculado),
                h != null ? h.getSiglasCursos() : null,
                h != null ? h.getNivel() : null,
                o != null ? o.inicio().format(HORA_FORMATO) : null,
                o != null ? o.fim().format(HORA_FORMATO) : null,
                salaEstadoService.minutosRestantes(o, agora),
                o != null ? o.deslocadaDe() : null,
                salaEstadoService.avisosDeslocamento(salaId, agora),
                salaEstadoService.proximaAula(salaId, agora)
        );
    }

    // O ESP32 chama isto periodicamente (ex: a cada 30s) para dizer
    // "estou online". Guardamos só o momento -- decidimos se está
    // online ou não a partir da FRESCURA deste valor (ver
    // PainelController). A actualizacao toca APENAS nas colunas do
    // heartbeat, para nunca desfazer uma ocupacao gravada ao mesmo
    // tempo por um toque de cartao.
    @PostMapping("/{salaId}/heartbeat")
    @Transactional
    public RfidResponseDTO heartbeat(@PathVariable Integer salaId) {
        int linhas = estadoSalaRepository.registarHeartbeat(salaId, LocalDateTime.now());
        if (linhas == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Sala não encontrada: " + salaId);
        }
        return new RfidResponseDTO(true, "HEARTBEAT", null, null, null, null, null, null, null);
    }

    @PostMapping("/{salaId}/rfid")
    @Transactional
    public RfidResponseDTO validarRfid(@PathVariable Integer salaId, @RequestBody RfidRequestDTO pedido) {

        // Bloqueia a linha desta sala ate ao fim da transaccao: dois
        // toques simultaneos sao tratados um de cada vez.
        EstadoSala estadoSala = estadoSalaRepository.findByIdParaActualizar(salaId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sala não encontrada: " + salaId));

        // Um UID vazio nunca pode identificar ninguem (sem esta
        // verificacao, "uid vazio" casava com docentes sem cartao).
        String uid = UidRfid.normalizar(pedido.uid());
        if (uid == null) {
            return erro("cartao_nao_reconhecido");
        }

        Optional<Docente> docenteOpt = docenteRepository.findByUidRfid(uid);
        if (docenteOpt.isEmpty() && pedido.uid() != null && !pedido.uid().trim().equals(uid)) {
            // Compatibilidade com UIDs gravados antes da normalizacao
            docenteOpt = docenteRepository.findByUidRfid(pedido.uid().trim());
        }
        if (docenteOpt.isEmpty()) {
            return erro("cartao_nao_reconhecido");
        }

        Docente docente = docenteOpt.get();
        if (!Boolean.TRUE.equals(docente.getAtivo())) {
            return erro("docente_inativo");
        }

        LocalDateTime agora = LocalDateTime.now();

        // Caso 1: a sala está "em curso" numa aula ou reserva que ESTE
        // docente pode controlar (e o docente do horario, ou um dos
        // docentes da disciplina) -> este toque significa "terminar",
        // mesmo que tenha sido um colega a inicia-la (e mesmo que o
        // horario ja tenha passado do fim e a tarefa automatica ainda
        // nao a tenha libertado).
        if (estadoSala.getEstado() == EstadoOcupacao.EM_CURSO) {
            boolean podeTerminar =
                    (estadoSala.getHorarioAtual() != null
                            && salaEstadoService.docentePodeControlar(docente, estadoSala.getHorarioAtual()))
                    || (estadoSala.getReservaAtual() != null
                            && salaEstadoService.docentePodeControlar(docente, estadoSala.getReservaAtual()));
            if (podeTerminar) {
                // Aula fixa terminada dentro do seu horario: lembra-o, para a sala nao voltar
                // a "Agendada" e um novo toque nao a reiniciar.
                Horario terminada = estadoSala.getHorarioAtual();
                if (terminada != null && !salaEstadoService.aulaExpirada(estadoSala, agora)
                        && !aulaTerminadaRepository.existsByHorarioIdAndData(terminada.getId(), agora.toLocalDate())) {
                    aulaTerminadaRepository.save(new AulaTerminada(terminada, agora.toLocalDate(), agora));
                }
                estadoSala.libertar();
                estadoSalaRepository.save(estadoSala);
                return new RfidResponseDTO(true, "FIM", null, null, null, null, null, null, null);
            }
        }

        // Caso 2: a sala ficou gravada como "em curso" de uma aula ou
        // reserva que ja acabou (docente esqueceu-se de tocar, outro
        // dia, ou horario apagado). Liberta-a ja, em vez de recusar o
        // docente seguinte com "sala_ja_em_uso" ate a tarefa agendada
        // correr.
        if (salaEstadoService.aulaExpirada(estadoSala, agora)) {
            estadoSala.libertar();
            estadoSalaRepository.save(estadoSala);
        }

        // Procura, entre o que esta previsto hoje nesta sala (aulas,
        // aulas deslocadas para aqui, reservas com disciplina), o que
        // este docente pode controlar e esta no intervalo.
        LocalTime hora = agora.toLocalTime();
        int tolerancia = salaEstadoService.toleranciaReservaMinutos();
        Ocupacao escolhida = null;
        boolean reservaForaDeTempo = false;
        boolean aulaJaTerminada = false;
        java.util.Set<Integer> terminadas = salaEstadoService.aulasTerminadas(agora.toLocalDate());

        for (Ocupacao o : salaEstadoService.ocupacoes(salaId, agora.toLocalDate())) {
            boolean estaNoIntervalo = !hora.isBefore(o.inicio()) && !hora.isAfter(o.fim());
            if (!estaNoIntervalo || !salaEstadoService.docentePodeControlar(docente, o)) {
                continue;
            }
            if (o.horario() != null && terminadas.contains(o.horario().getId())) {
                aulaJaTerminada = true;
                continue;
            }
            if (o.reserva() != null) {
                // Reserva com disciplina: so se ainda ninguem a iniciou e
                // dentro da tolerancia depois do inicio.
                if (o.reserva().getIniciadaEm() != null) {
                    continue;
                }
                if (hora.isAfter(o.inicio().plusMinutes(tolerancia))) {
                    reservaForaDeTempo = true;
                    continue;
                }
            }
            escolhida = o;
            break;
        }

        if (escolhida == null) {
            return erro(aulaJaTerminada ? "aula_ja_terminada"
                    : reservaForaDeTempo ? "reserva_libertada" : "docente_nao_pertence_a_aula");
        }

        if (estadoSala.getEstado() == EstadoOcupacao.EM_CURSO) {
            return erro("sala_ja_em_uso");
        }

        estadoSala.setEstado(EstadoOcupacao.EM_CURSO);
        estadoSala.setDocenteAtual(docente);
        if (escolhida.horario() != null) {
            estadoSala.setHorarioAtual(escolhida.horario());
            estadoSala.setReservaAtual(null);
        } else {
            Reserva reserva = escolhida.reserva();
            reserva.setIniciadaEm(agora);
            reservaRepository.save(reserva);
            estadoSala.setReservaAtual(reserva);
            estadoSala.setHorarioAtual(null);
        }
        estadoSalaRepository.save(estadoSala);

        Horario h = escolhida.horario();
        return new RfidResponseDTO(
                true, "INICIO", null,
                escolhida.titulo(),
                docente.getNome(),
                h != null ? h.getSiglasCursos() : null,
                h != null ? h.getNivel() : null,
                escolhida.inicio().format(HORA_FORMATO),
                escolhida.fim().format(HORA_FORMATO)
        );
    }

    private RfidResponseDTO erro(String motivo) {
        return new RfidResponseDTO(false, null, motivo, null, null, null, null, null, null);
    }
}
