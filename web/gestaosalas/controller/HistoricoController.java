package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.LinhaDeslocamentoDTO;
import com.uem.gestaosalas.dto.LinhaReservaDTO;
import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.Reserva;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Historico (so para administradores): reservas e deslocamentos que ja
 * passaram, ou que foram cancelados/anulados ou nao usados.
 */
@Controller
public class HistoricoController {

    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;

    public HistoricoController(ReservaRepository reservaRepository,
                               DeslocamentoRepository deslocamentoRepository) {
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
    }

    @GetMapping("/historico")
    public String historico(Model model) {
        LocalDateTime agora = LocalDateTime.now();

        List<LinhaReservaDTO> reservas = reservaRepository.findAll().stream()
                .map(r -> ReservaController.paraLinha(r, agora))
                .filter(l -> l.reserva().getEstado() != EstadoReserva.ATIVA
                        || "Realizada".equals(l.estadoTexto()))
                .sorted((a, b) -> {
                    int porData = b.reserva().getData().compareTo(a.reserva().getData());
                    return porData != 0 ? porData
                            : b.reserva().getHoraInicio().compareTo(a.reserva().getHoraInicio());
                })
                .toList();

        List<LinhaDeslocamentoDTO> deslocamentos = deslocamentoRepository.findAll().stream()
                .map(d -> DeslocamentoController.paraLinha(d, agora))
                .filter(l -> l.deslocamento().getEstado() != EstadoDeslocamento.ATIVO
                        || "Realizado".equals(l.estadoTexto()))
                .sorted((a, b) -> b.deslocamento().getData().compareTo(a.deslocamento().getData()))
                .toList();

        model.addAttribute("reservas", reservas);
        model.addAttribute("deslocamentos", deslocamentos);
        return "historico";
    }
}
