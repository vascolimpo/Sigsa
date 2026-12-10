package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Curso;
import com.uem.gestaosalas.repository.CursoRepository;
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

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/cursos")
public class CursoController {

    private final CursoRepository cursoRepository;
    private final HorarioRepository horarioRepository;

    public CursoController(CursoRepository cursoRepository, HorarioRepository horarioRepository) {
        this.cursoRepository = cursoRepository;
        this.horarioRepository = horarioRepository;
    }

    @GetMapping
    public String listar(Model model) {
        List<Curso> cursos = cursoRepository.findAll();
        model.addAttribute("cursos", cursos);
        // Para o filtro "com / sem horarios"
        Set<Integer> comHorario = horarioRepository.findAll().stream()
                .flatMap(h -> h.getCursosTodos().stream()).map(c -> c.getId()).collect(Collectors.toSet());
        model.addAttribute("cursosComHorario", comHorario);
        return "cursos/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("curso", new Curso());
        return "cursos/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Curso curso = cursoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Curso não encontrado: " + id));
        model.addAttribute("curso", curso);
        return "cursos/formulario";
    }

    @PostMapping
    public String salvar(@Valid @ModelAttribute("curso") Curso curso,
                          BindingResult resultado,
                          RedirectAttributes redirectAttributes) {

        if (curso.getSigla() != null && !resultado.hasFieldErrors("sigla")) {
            cursoRepository.findBySigla(curso.getSigla().trim()).ifPresent(outro -> {
                if (!outro.getId().equals(curso.getId())) {
                    resultado.rejectValue("sigla", "sigla.duplicada", "Já existe um curso com esta sigla.");
                }
            });
        }
        if (resultado.hasErrors()) {
            return "cursos/formulario";
        }

        try {
            cursoRepository.save(curso);
        } catch (DataIntegrityViolationException e) {
            resultado.reject("curso.duplicado", "Já existe um curso com esta sigla.");
            return "cursos/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem", "Curso guardado com sucesso.");
        return "redirect:/cursos";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        try {
            cursoRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", "Curso removido.");
        } catch (DataIntegrityViolationException e) {
            // Acontece quando o curso ainda tem horarios associados
            // (protecao "ON DELETE RESTRICT" definida em schema.sql).
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover este curso: ainda existem horários associados a ele.");
        }
        return "redirect:/cursos";
    }
}