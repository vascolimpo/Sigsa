package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.PainelSalaDTO;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Sala;
import com.uem.gestaosalas.repository.EstadoSalaRepository;
import com.uem.gestaosalas.repository.SalaRepository;
import com.uem.gestaosalas.service.Ocupacao;
import com.uem.gestaosalas.service.SalaEstadoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Rota consumida pela pagina do painel (painel.html), que faz
 * polling periodico para se manter actualizada, e mais tarde
 * tambem sera consumida pelo proprio ESP32.
 */
@RestController
@RequestMapping("/api/painel")
public class PainelController {

    // Se nao chegar nenhum heartbeat deste dispositivo ha mais de
    // 90 segundos, consideramo-lo offline -- mesmo que o campo
    // "dispositivo_online" na base de dados ainda diga "true".
    private static final long SEGUNDOS_ATE_CONSIDERAR_OFFLINE = 90;

    private final SalaRepository salaRepository;
    private final EstadoSalaRepository estadoSalaRepository;
    private final SalaEstadoService salaEstadoService;

    public PainelController(SalaRepository salaRepository,
                             EstadoSalaRepository estadoSalaRepository,
                             SalaEstadoService salaEstadoService) {
        this.salaRepository = salaRepository;
        this.estadoSalaRepository = estadoSalaRepository;
        this.salaEstadoService = salaEstadoService;
    }

    @GetMapping("/estados")
    public List<PainelSalaDTO> estados() {
        List<Sala> salas = salaRepository.findAll();

        Map<Integer, EstadoSala> estadosPorSala = estadoSalaRepository.findAll().stream()
                .collect(Collectors.toMap(EstadoSala::getSalaId, es -> es));

        return salas.stream()
                .map(sala -> paraDTO(sala, estadosPorSala.get(sala.getId())))
                .toList();
    }

    private PainelSalaDTO paraDTO(Sala sala, EstadoSala estadoSala) {
        if (estadoSala == null) {
            return new PainelSalaDTO(sala.getId(), sala.getIdentificador(),
                    "SEM_ESTADO", null, null, null, null, null, null, null, null,
                    false, null, null, List.of(), null,
                    sigla(sala), nomeDep(sala));
        }

        LocalDateTime agora = LocalDateTime.now();
        boolean online = estaOnlineAgora(estadoSala);
        SalaEstadoService.EstadoCalculado calculado = salaEstadoService.calcular(estadoSala, agora);
        Ocupacao ocupacao = calculado.ocupacao();
        Horario horario = calculado.horario();

        return new PainelSalaDTO(
                sala.getId(),
                sala.getIdentificador(),
                calculado.estado().name(),
                ocupacao != null ? ocupacao.tipo() : null,
                ocupacao != null ? ocupacao.titulo() : null,
                salaEstadoService.docentesParaMostrar(calculado),
                horario != null ? horario.getSiglasCursos() : null,
                horario != null ? horario.getNivel() : null,
                horario != null ? horario.getDiaSemana().name() : null,
                ocupacao != null ? ocupacao.inicio() : null,
                ocupacao != null ? ocupacao.fim() : null,
                online,
                salaEstadoService.minutosRestantes(ocupacao, agora),
                ocupacao != null ? ocupacao.deslocadaDe() : null,
                salaEstadoService.avisosDeslocamento(sala.getId(), agora),
                salaEstadoService.proximaAula(sala.getId(), agora),
                sigla(sala),
                nomeDep(sala)
        );
    }

    private static String sigla(Sala sala) {
        return sala.getDepartamento() != null ? sala.getDepartamento().getSigla() : null;
    }

    private static String nomeDep(Sala sala) {
        return sala.getDepartamento() != null ? sala.getDepartamento().getNome() : null;
    }

    private boolean estaOnlineAgora(EstadoSala estadoSala) {
        LocalDateTime ultimoHeartbeat = estadoSala.getUltimoHeartbeat();
        if (ultimoHeartbeat == null) {
            return false;
        }
        LocalDateTime limite = LocalDateTime.now().minusSeconds(SEGUNDOS_ATE_CONSIDERAR_OFFLINE);
        return ultimoHeartbeat.isAfter(limite);
    }
}