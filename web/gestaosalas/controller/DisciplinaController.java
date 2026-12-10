package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Disciplina;
import com.uem.gestaosalas.model.Docente;
import com.uem.gestaosalas.repository.DisciplinaRepository;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.repository.DocenteRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cada disciplina tem um Regente (obrigatorio) e ate 2 Assistentes
 * (opcionais). Qualquer um dos tres pode iniciar e terminar aulas.
 */
@Controller
@RequestMapping("/disciplinas")
public class DisciplinaController {

    private final DisciplinaRepository disciplinaRepository;
    private final DocenteRepository docenteRepository;
    private final HorarioRepository horarioRepository;

    public DisciplinaController(DisciplinaRepository disciplinaRepository,
                                DocenteRepository docenteRepository,
                                HorarioRepository horarioRepository) {
        this.disciplinaRepository = disciplinaRepository;
        this.docenteRepository = docenteRepository;
        this.horarioRepository = horarioRepository;
    }

    @GetMapping
    public String listar(Model model) {
        List<Disciplina> disciplinas = disciplinaRepository.findAll();
        model.addAttribute("disciplinas", disciplinas);
        // Para o filtro "com / sem horario"
        Set<Integer> comHorario = horarioRepository.findAll().stream()
                .map(h -> h.getDisciplina().getId()).collect(Collectors.toSet());
        model.addAttribute("disciplinasComHorario", comHorario);
        return "disciplinas/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("disciplina", new Disciplina());
        carregarDocentes(model, null, null, null);
        return "disciplinas/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Disciplina disciplina = disciplinaRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Disciplina não encontrada: " + id));
        model.addAttribute("disciplina", disciplina);

        List<Docente> assistentes = disciplina.getAssistentesOrdenados();
        carregarDocentes(model,
                disciplina.getRegente() != null ? disciplina.getRegente().getId() : null,
                assistentes.size() > 0 ? assistentes.get(0).getId() : null,
                assistentes.size() > 1 ? assistentes.get(1).getId() : null);
        return "disciplinas/formulario";
    }

    @PostMapping
    public String salvar(@Valid @ModelAttribute("disciplina") Disciplina disciplina,
                          BindingResult resultado,
                          @RequestParam(required = false) Integer regente,
                          @RequestParam(required = false) Integer assistente1,
                          @RequestParam(required = false) Integer assistente2,
                          Model model,
                          RedirectAttributes redirectAttributes) {

        if (disciplina.getCodigo() != null && !resultado.hasFieldErrors("codigo")) {
            disciplinaRepository.findByCodigo(disciplina.getCodigo().trim()).ifPresent(outra -> {
                if (!outra.getId().equals(disciplina.getId())) {
                    resultado.rejectValue("codigo", "codigo.duplicado", "Já existe uma disciplina com este código.");
                }
            });
        }
        Docente docenteRegente = null;
        Set<Docente> assistentes = new LinkedHashSet<>();

        if (regente == null) {
            resultado.reject("regente.obrigatorio", "Escolha o regente da disciplina.");
        } else {
            List<Integer> ids = new ArrayList<>();
            ids.add(regente);
            if (assistente1 != null) {
                ids.add(assistente1);
            }
            if (assistente2 != null) {
                ids.add(assistente2);
            }

            if (ids.stream().distinct().count() != ids.size()) {
                resultado.reject("docentes.repetidos",
                        "O mesmo docente foi escolhido mais de uma vez (regente e assistentes têm de ser pessoas diferentes).");
            } else {
                List<Docente> encontrados = docenteRepository.findAllById(ids);
                if (encontrados.size() != ids.size()) {
                    resultado.reject("docentes.inexistente", "Um dos docentes escolhidos já não existe.");
                } else {
                    for (Docente d : encontrados) {
                        if (d.getId().equals(regente)) {
                            docenteRegente = d;
                        } else {
                            assistentes.add(d);
                        }
                    }
                }
            }
        }

        if (resultado.hasErrors()) {
            carregarDocentes(model, regente, assistente1, assistente2);
            return "disciplinas/formulario";
        }

        disciplina.setRegente(docenteRegente);
        disciplina.setAssistentes(assistentes);
        try {
            disciplinaRepository.save(disciplina);
        } catch (DataIntegrityViolationException e) {
            resultado.reject("disciplina.duplicada", "Já existe uma disciplina com este código.");
            carregarDocentes(model, regente, assistente1, assistente2);
            return "disciplinas/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem", "Disciplina guardada com sucesso.");
        return "redirect:/disciplinas";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        try {
            disciplinaRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", "Disciplina removida.");
        } catch (DataIntegrityViolationException e) {
            // Acontece quando a disciplina ainda tem horarios associados
            // (protecao "ON DELETE RESTRICT" definida em schema.sql).
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover esta disciplina: ainda existem horários associados a ela.");
        }
        return "redirect:/disciplinas";
    }

    private void carregarDocentes(Model model, Integer regente, Integer a1, Integer a2) {
        model.addAttribute("docentes", docenteRepository.findAll().stream()
                .filter(d -> Boolean.TRUE.equals(d.getAtivo())
                        || d.getId().equals(regente) || d.getId().equals(a1) || d.getId().equals(a2))
                .sorted((x, y) -> x.getNome().compareToIgnoreCase(y.getNome()))
                .toList());
        model.addAttribute("regenteSel", regente);
        model.addAttribute("assistente1Sel", a1);
        model.addAttribute("assistente2Sel", a2);
    }
}
