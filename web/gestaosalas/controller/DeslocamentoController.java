package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.LinhaDeslocamentoDTO;
import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.*;
import com.uem.gestaosalas.service.CapacidadeInferiorException;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Deslocar uma aula fixa para outra sala, so numa data. O painel passa
 * a mostrar, na sala original, para onde a aula foi, e na sala nova,
 * que a aula veio de la.
 */
@Controller
@RequestMapping("/deslocamentos")
public class DeslocamentoController {

    private final DeslocamentoRepository deslocamentoRepository;
    private final HorarioRepository horarioRepository;
    private final SalaRepository salaRepository;
    private final ReservaService reservaService;
    private final SalaEstadoService salaEstadoService;

    public DeslocamentoController(DeslocamentoRepository deslocamentoRepository,
                                  HorarioRepository horarioRepository,
                                  SalaRepository salaRepository,
                                  ReservaService reservaService,
                                  SalaEstadoService salaEstadoService) {
        this.deslocamentoRepository = deslocamentoRepository;
        this.horarioRepository = horarioRepository;
        this.salaRepository = salaRepository;
        this.reservaService = reservaService;
        this.salaEstadoService = salaEstadoService;
    }

    @GetMapping
    public String listar(Model model) {
        LocalDateTime agora = LocalDateTime.now();
        List<LinhaDeslocamentoDTO> proximos = deslocamentoRepository
                .findByDataGreaterThanEqualOrderByDataAscIdAsc(agora.toLocalDate()).stream()
                .map(d -> paraLinha(d, agora))
                .filter(l -> l.deslocamento().getEstado() == EstadoDeslocamento.ATIVO)
                .toList();
        model.addAttribute("deslocamentos", proximos);
        return "deslocamentos/lista";
    }

    @GetMapping("/novo")
    public String formNovo(@RequestParam(required = false) Integer horarioId,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                           Model model) {
        carregarListas(model);
        model.addAttribute("horarioId", horarioId);
        model.addAttribute("data", data != null ? data : LocalDate.now());
        return "deslocamentos/formulario";
    }

    @PostMapping
    public String guardar(@RequestParam(required = false) Integer horarioId,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                          @RequestParam(required = false) Integer salaDestinoId,
                          @RequestParam(required = false) String motivo,
                          @RequestParam(required = false) String aceitarCapacidade,
                          Principal principal,
                          Model model,
                          RedirectAttributes redirectAttributes) {
        try {
            reservaService.deslocar(horarioId, data, salaDestinoId, motivo, aceitarCapacidade != null,
                    principal != null ? principal.getName() : null, LocalDateTime.now());
        } catch (CapacidadeInferiorException e) {
            carregarListas(model);
            model.addAttribute("avisosCapacidade", e.getAvisos());
            model.addAttribute("horarioId", horarioId);
            model.addAttribute("data", data);
            model.addAttribute("salaDestinoId", salaDestinoId);
            model.addAttribute("motivo", motivo);
            return "deslocamentos/formulario";
        } catch (RegraNegocioException e) {
            carregarListas(model);
            model.addAttribute("erro", e.getMessage());
            model.addAttribute("horarioId", horarioId);
            model.addAttribute("data", data);
            model.addAttribute("salaDestinoId", salaDestinoId);
            model.addAttribute("motivo", motivo);
            return "deslocamentos/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem",
                "Aula deslocada. O painel já mostra a nova sala.");
        return "redirect:/deslocamentos";
    }

    @PostMapping("/{id}/anular")
    public String anular(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        try {
            reservaService.anularDeslocamento(id, LocalDateTime.now());
            redirectAttributes.addFlashAttribute("mensagem", "Deslocamento anulado. A aula volta à sala original.");
        } catch (RegraNegocioException e) {
            redirectAttributes.addFlashAttribute("erro", e.getMessage());
        }
        return "redirect:/deslocamentos";
    }

    /**
     * Salas e se estao livres para a aula escolhida nessa data (JSON).
     * Serve ao formulario para marcar como ocupadas as salas indisponiveis.
     */
    @GetMapping("/salas-livres")
    @ResponseBody
    public List<Map<String, Object>> salasLivres(@RequestParam Integer horarioId,
                                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        Horario h = horarioRepository.findById(horarioId).orElse(null);
        List<Map<String, Object>> resultado = new ArrayList<>();
        if (h == null) {
            return resultado;
        }
        for (Sala s : salaRepository.findAll()) {
            if (s.getId().equals(h.getSala().getId())) {
                continue;
            }
            var conflito = salaEstadoService.conflito(s.getId(), data, h.getHoraInicio(), h.getHoraFim());
            resultado.add(Map.of(
                    "id", s.getId(),
                    "livre", conflito == null,
                    "motivo", conflito == null ? "" : conflito.titulo()));
        }
        return resultado;
    }

    static LinhaDeslocamentoDTO paraLinha(Deslocamento d, LocalDateTime agora) {
        if (d.getEstado() == EstadoDeslocamento.CANCELADO) {
            return new LinhaDeslocamentoDTO(d, "Anulado", "selo-neutro", false);
        }
        LocalDate hoje = agora.toLocalDate();
        boolean terminou = d.getData().isBefore(hoje)
                || (d.getData().equals(hoje) && agora.toLocalTime().isAfter(d.getHorario().getHoraFim()));
        if (terminou) {
            return new LinhaDeslocamentoDTO(d, "Realizado", "selo-livre", false);
        }
        boolean aDecorrer = d.getData().equals(hoje) && !agora.toLocalTime().isBefore(d.getHorario().getHoraInicio());
        return aDecorrer
                ? new LinhaDeslocamentoDTO(d, "A decorrer", "selo-em-curso", false)
                : new LinhaDeslocamentoDTO(d, "Marcado", "selo-agendada", true);
    }

    private void carregarListas(Model model) {
        List<Horario> aulas = new ArrayList<>(horarioRepository.findAll());
        aulas.sort(Comparator.comparing(Horario::getDiaSemana).thenComparing(Horario::getHoraInicio));
        model.addAttribute("aulas", aulas);
        model.addAttribute("salas", salaRepository.findAll());
    }
}
