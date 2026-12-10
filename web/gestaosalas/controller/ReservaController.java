package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.LinhaReservaDTO;
import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.*;
import com.uem.gestaosalas.service.CapacidadeInferiorException;
import com.uem.gestaosalas.service.ConflitoComAulasException;
import com.uem.gestaosalas.service.Ocupacao;
import com.uem.gestaosalas.service.ResultadoCancelamento;
import com.uem.gestaosalas.service.RegraNegocioException;
import com.uem.gestaosalas.service.ReservaService;
import com.uem.gestaosalas.service.SalaEstadoService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reservas de sala feitas por um administrador: ocupam uma sala numa
 * data e intervalo. Com disciplina, os docentes dela controlam a sala
 * com o cartao; sem disciplina, o estado da sala segue so a hora.
 */
@Controller
@RequestMapping("/reservas")
public class ReservaController {

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final ReservaRepository reservaRepository;
    private final SalaRepository salaRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final ReservaService reservaService;
    private final SalaEstadoService salaEstadoService;

    public ReservaController(ReservaRepository reservaRepository,
                             SalaRepository salaRepository,
                             DisciplinaRepository disciplinaRepository,
                             ReservaService reservaService,
                             SalaEstadoService salaEstadoService) {
        this.reservaRepository = reservaRepository;
        this.salaRepository = salaRepository;
        this.disciplinaRepository = disciplinaRepository;
        this.reservaService = reservaService;
        this.salaEstadoService = salaEstadoService;
    }

    @GetMapping
    public String listar(Model model) {
        LocalDateTime agora = LocalDateTime.now();
        List<LinhaReservaDTO> proximas = reservaRepository
                .findByDataGreaterThanEqualOrderByDataAscHoraInicioAsc(agora.toLocalDate()).stream()
                .map(r -> paraLinha(r, agora))
                .filter(l -> l.reserva().getEstado() == EstadoReserva.ATIVA
                        && !"Realizada".equals(l.estadoTexto()))
                .map(l -> l.cancelavel()
                        ? l.comDevolviveis(reservaService.aulasDevolviveis(l.reserva().getId()))
                        : l)
                .toList();
        model.addAttribute("reservas", proximas);
        model.addAttribute("tolerancia", salaEstadoService.toleranciaReservaMinutos());
        return "reservas/lista";
    }

    @GetMapping("/nova")
    public String formNova(Model model) {
        carregarListas(model);
        model.addAttribute("data", LocalDate.now());
        return "reservas/formulario";
    }

    @PostMapping
    public String guardar(@RequestParam(required = false) Integer salaId,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaInicio,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime horaFim,
                          @RequestParam(required = false) String titulo,
                          @RequestParam(required = false) Integer disciplinaId,
                          @RequestParam(required = false) String confirmar,
                          @RequestParam(required = false) String aceitarCapacidade,
                          @RequestParam Map<String, String> todos,
                          Principal principal,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        // Salas de destino escolhidas para as aulas a deslocar (campos "destino_<id da aula>"),
        // so valem se o administrador confirmou o deslocamento.
        Map<Integer, Integer> destinos = new LinkedHashMap<>();
        if (confirmar != null) {
            for (Map.Entry<String, String> e : todos.entrySet()) {
                if (e.getKey().startsWith("destino_") && e.getValue() != null && !e.getValue().isBlank()) {
                    try {
                        destinos.put(Integer.valueOf(e.getKey().substring("destino_".length())),
                                Integer.valueOf(e.getValue().trim()));
                    } catch (NumberFormatException ignorado) {
                        // campo mal formado: e ignorado e o servico pede a escolha de novo
                    }
                }
            }
        }
        try {
            Reserva reserva = reservaService.criarReserva(salaId, data, horaInicio, horaFim, titulo, disciplinaId,
                    destinos, aceitarCapacidade != null, principal != null ? principal.getName() : null,
                    LocalDateTime.now());
            int deslocadas = reservaService.aulasDevolviveis(reserva.getId()).size();
            redirectAttributes.addFlashAttribute("mensagem", deslocadas == 0
                    ? "Reserva guardada com sucesso."
                    : "Reserva guardada. " + deslocadas + (deslocadas == 1 ? " aula foi deslocada" : " aulas foram deslocadas")
                      + " para outras salas.");
        } catch (CapacidadeInferiorException e) {
            devolverFormulario(model, salaId, data, horaInicio, horaFim, titulo, disciplinaId);
            model.addAttribute("avisosCapacidade", e.getAvisos());
            model.addAttribute("plano", e.getAulas());
            model.addAttribute("escolhidos", destinos);
            return "reservas/formulario";
        } catch (ConflitoComAulasException e) {
            devolverFormulario(model, salaId, data, horaInicio, horaFim, titulo, disciplinaId);
            model.addAttribute("aviso", e.getMessage());
            model.addAttribute("plano", e.getAulas());
            model.addAttribute("escolhidos", destinos);
            return "reservas/formulario";
        } catch (RegraNegocioException e) {
            devolverFormulario(model, salaId, data, horaInicio, horaFim, titulo, disciplinaId);
            model.addAttribute("erro", e.getMessage());
            return "reservas/formulario";
        }
        return "redirect:/reservas";
    }

    private void devolverFormulario(Model model, Integer salaId, LocalDate data,
                                    LocalTime horaInicio, LocalTime horaFim, String titulo, Integer disciplinaId) {
        carregarListas(model);
        model.addAttribute("salaId", salaId);
        model.addAttribute("data", data);
        model.addAttribute("horaInicio", horaInicio);
        model.addAttribute("horaFim", horaFim);
        model.addAttribute("titulo", titulo);
        model.addAttribute("disciplinaId", disciplinaId);
    }

    @PostMapping("/{id}/cancelar")
    public String cancelar(@PathVariable Integer id,
                           @RequestParam(required = false) List<Integer> devolver,
                           @RequestParam(required = false) String semDevolver,
                           RedirectAttributes redirectAttributes) {
        List<Integer> ids = (semDevolver != null || devolver == null) ? List.of() : devolver;
        try {
            ResultadoCancelamento r = reservaService.cancelarReserva(id, ids, LocalDateTime.now());
            String mensagem = "Reserva cancelada. A sala ficou disponível.";
            if (r.devolvidas() > 0) {
                mensagem += " " + r.devolvidas() + (r.devolvidas() == 1 ? " aula voltou" : " aulas voltaram")
                        + " à sala original.";
            }
            redirectAttributes.addFlashAttribute("mensagem", mensagem);
            if (!r.naoDevolvidas().isEmpty()) {
                redirectAttributes.addFlashAttribute("erro",
                        "Não foi possível devolver à sala original: " + String.join("; ", r.naoDevolvidas()));
            }
        } catch (RegraNegocioException e) {
            redirectAttributes.addFlashAttribute("erro", e.getMessage());
        }
        return "redirect:/reservas";
    }

    /**
     * O que ja ocupa uma sala numa data (JSON). Serve ao formulario para
     * mostrar, enquanto se escolhe a sala e a data, que intervalos estao ocupados.
     */
    @GetMapping("/ocupacao")
    @ResponseBody
    public List<Map<String, String>> ocupacao(@RequestParam Integer salaId,
                                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return salaEstadoService.ocupacoes(salaId, data).stream()
                .map(o -> Map.of(
                        "inicio", o.inicio().format(HORA),
                        "fim", o.fim().format(HORA),
                        "tipo", o.tipo(),
                        "descricao", descrever(o)))
                .toList();
    }

    private String descrever(Ocupacao o) {
        if (o.horario() != null) {
            String extra = o.deslocadaDe() != null ? " (deslocada de " + o.deslocadaDe() + ")" : "";
            return o.titulo() + " — " + o.horario().getSiglasCursos() + " " + o.horario().getNivel() + "º ano" + extra;
        }
        return o.titulo() + " (reserva)";
    }

    /** Traduz o estado da reserva para a pagina (e diz se ainda pode ser cancelada). */
    static LinhaReservaDTO paraLinha(Reserva r, LocalDateTime agora) {
        switch (r.getEstado()) {
            case CANCELADA:
                return new LinhaReservaDTO(r, "Cancelada", "selo-neutro", false);
            case NAO_USADA:
                return new LinhaReservaDTO(r, "Não usada", "selo-neutro", false);
            default:
                break;
        }
        LocalDate hoje = agora.toLocalDate();
        LocalTime hora = agora.toLocalTime();
        boolean terminou = r.getData().isBefore(hoje)
                || (r.getData().equals(hoje) && hora.isAfter(r.getHoraFim()));
        if (terminou) {
            return new LinhaReservaDTO(r, "Realizada", "selo-livre", false);
        }
        boolean aDecorrer = r.getData().equals(hoje) && !hora.isBefore(r.getHoraInicio());
        return aDecorrer
                ? new LinhaReservaDTO(r, "A decorrer", "selo-em-curso", true)
                : new LinhaReservaDTO(r, "Marcada", "selo-agendada", true);
    }

    private void carregarListas(Model model) {
        model.addAttribute("salas", salaRepository.findAll());
        model.addAttribute("disciplinas", disciplinaRepository.findAll());
    }
}
