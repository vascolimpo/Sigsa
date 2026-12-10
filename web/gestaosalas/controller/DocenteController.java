package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Disciplina;
import com.uem.gestaosalas.model.Docente;
import com.uem.gestaosalas.repository.DisciplinaRepository;
import com.uem.gestaosalas.repository.DocenteRepository;
import com.uem.gestaosalas.util.UidRfid;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
@RequestMapping("/docentes")
public class DocenteController {

    private final DocenteRepository docenteRepository;
    private final DisciplinaRepository disciplinaRepository;

    public DocenteController(DocenteRepository docenteRepository, DisciplinaRepository disciplinaRepository) {
        this.docenteRepository = docenteRepository;
        this.disciplinaRepository = disciplinaRepository;
    }

    // Lista todos os docentes
    @GetMapping
    public String listar(Model model) {
        List<Docente> docentes = docenteRepository.findAll();
        model.addAttribute("docentes", docentes);

        // Para os filtros: disciplinas e funcoes de cada docente (valores separados por "|").
        Map<Integer, Set<String>> disciplinas = new HashMap<>();
        Map<Integer, Set<String>> funcoes = new HashMap<>();
        for (Disciplina d : disciplinaRepository.findAll()) {
            if (d.getRegente() != null) {
                disciplinas.computeIfAbsent(d.getRegente().getId(), k -> new LinkedHashSet<>()).add(d.getNome());
                funcoes.computeIfAbsent(d.getRegente().getId(), k -> new LinkedHashSet<>()).add("Regente");
            }
            for (Docente a : d.getAssistentes()) {
                disciplinas.computeIfAbsent(a.getId(), k -> new LinkedHashSet<>()).add(d.getNome());
                funcoes.computeIfAbsent(a.getId(), k -> new LinkedHashSet<>()).add("Assistente");
            }
        }
        Map<Integer, String> disciplinasTxt = new HashMap<>();
        disciplinas.forEach((k, v) -> disciplinasTxt.put(k, String.join("|", v)));
        Map<Integer, String> funcoesTxt = new HashMap<>();
        funcoes.forEach((k, v) -> funcoesTxt.put(k, String.join("|", v)));
        model.addAttribute("disciplinasDoDocente", disciplinasTxt);
        model.addAttribute("funcoesDoDocente", funcoesTxt);
        return "docentes/lista";
    }

    // Formulário para criar um novo docente
    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("docente", new Docente());
        return "docentes/formulario";
    }

    // Formulário para editar um docente existente
    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Docente docente = docenteRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Docente não encontrado: " + id));
        model.addAttribute("docente", docente);
        return "docentes/formulario";
    }

    // Grava um docente novo OU actualiza um existente
    // (se "id" vier preenchido no formulário, é uma actualização)
    @PostMapping
    public String salvar(@Valid @ModelAttribute("docente") Docente docente,
                          BindingResult resultado,
                          RedirectAttributes redirectAttributes) {

        // O campo do cartao e opcional: "" passa a null (senao dois
        // docentes sem cartao violavam a restricao de unicidade) e o
        // UID fica num formato unico (maiusculas, sem espacos/":"/"-").
        docente.setUidRfid(UidRfid.normalizar(docente.getUidRfid()));
        if (docente.getUidRfid() != null) {
            docenteRepository.findByUidRfid(docente.getUidRfid()).ifPresent(outro -> {
                if (!outro.getId().equals(docente.getId())) {
                    resultado.rejectValue("uidRfid", "uid.duplicado",
                            "Este cartão já está associado a outro docente.");
                }
            });
        }

        if (docente.getEmail() != null && !resultado.hasFieldErrors("email")) {
            docenteRepository.findByEmail(docente.getEmail().trim()).ifPresent(outro -> {
                if (!outro.getId().equals(docente.getId())) {
                    resultado.rejectValue("email", "email.duplicado", "Já existe um docente com este email.");
                }
            });
        }
        if (resultado.hasErrors()) {
            // Devolve ao formulário, mantendo os dados já preenchidos
            // e mostrando as mensagens de validação (@NotBlank, @Email, etc.)
            return "docentes/formulario";
        }

        try {
            docenteRepository.save(docente);
        } catch (DataIntegrityViolationException e) {
            // dois pedidos ao mesmo tempo com o mesmo email ou cartao
            resultado.reject("docente.duplicado", "Já existe um docente com este email ou este cartão.");
            return "docentes/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem", "Docente guardado com sucesso.");
        return "redirect:/docentes";
    }

    // Remove um docente
    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        // Regente ou assistente de alguma disciplina: nao se remove (a disciplina ficaria sem docente)
        List<String> disciplinas = disciplinaRepository.findAll().stream()
                .filter(d -> (d.getRegente() != null && d.getRegente().getId().equals(id))
                        || d.getAssistentes().stream().anyMatch(a -> a.getId().equals(id)))
                .map(Disciplina::getNome)
                .sorted()
                .toList();
        if (!disciplinas.isEmpty()) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover este docente: é regente ou assistente de "
                    + String.join(", ", disciplinas) + ". Retire-o primeiro da disciplina (menu Disciplinas) "
                    + "ou desative-o.");
            return "redirect:/docentes";
        }
        try {
            docenteRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", "Docente removido.");
        } catch (DataIntegrityViolationException e) {
            // Acontece quando o docente ainda tem horarios associados
            // (protecao "ON DELETE RESTRICT" definida em schema.sql).
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover este docente: ainda existem horários associados a ele. "
                    + "Desative-o em vez de o remover, ou apague primeiro os horários associados.");
        }
        return "redirect:/docentes";
    }
}