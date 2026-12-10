package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Departamento;
import com.uem.gestaosalas.repository.DepartamentoRepository;
import com.uem.gestaosalas.repository.SalaRepository;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.Map;

@Controller
@RequestMapping("/departamentos")
public class DepartamentoController {

    private final DepartamentoRepository departamentoRepository;
    private final SalaRepository salaRepository;

    public DepartamentoController(DepartamentoRepository departamentoRepository, SalaRepository salaRepository) {
        this.departamentoRepository = departamentoRepository;
        this.salaRepository = salaRepository;
    }

    @GetMapping
    public String listar(Model model) {
        model.addAttribute("departamentos", departamentoRepository.findAllByOrderBySiglaAsc());
        Map<Integer, Long> salasPorDepartamento = new HashMap<>();
        departamentoRepository.findAll().forEach(d ->
                salasPorDepartamento.put(d.getId(), salaRepository.countByDepartamentoId(d.getId())));
        model.addAttribute("salasPorDepartamento", salasPorDepartamento);
        return "departamentos/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("departamento", new Departamento());
        return "departamentos/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Departamento d = departamentoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Departamento não encontrado: " + id));
        model.addAttribute("departamento", d);
        return "departamentos/formulario";
    }

    @PostMapping
    public String salvar(@Valid @ModelAttribute("departamento") Departamento departamento,
                         BindingResult resultado,
                         RedirectAttributes redirectAttributes) {
        if (departamento.getSigla() != null && !resultado.hasFieldErrors("sigla")) {
            departamento.setSigla(departamento.getSigla().trim().toUpperCase());
            departamentoRepository.findBySigla(departamento.getSigla()).ifPresent(outro -> {
                if (!outro.getId().equals(departamento.getId())) {
                    resultado.rejectValue("sigla", "sigla.duplicada", "Já existe um departamento com esta sigla.");
                }
            });
        }
        if (resultado.hasErrors()) {
            return "departamentos/formulario";
        }
        try {
            departamentoRepository.save(departamento);
        } catch (DataIntegrityViolationException e) {
            resultado.reject("departamento.duplicado", "Já existe um departamento com esta sigla.");
            return "departamentos/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem", "Departamento guardado com sucesso.");
        return "redirect:/departamentos";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        long salas = salaRepository.countByDepartamentoId(id);
        if (salas > 0) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover este departamento: " + salas
                    + (salas == 1 ? " sala pertence-lhe." : " salas pertencem-lhe.")
                    + " Mude o departamento dessas salas primeiro.");
            return "redirect:/departamentos";
        }
        try {
            departamentoRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", "Departamento removido.");
        } catch (DataIntegrityViolationException e) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover este departamento: ainda está em uso.");
        }
        return "redirect:/departamentos";
    }
}
