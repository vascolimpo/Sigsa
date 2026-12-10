package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.repository.AuditoriaRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Pagina de consulta da auditoria (so leitura, so para administradores). */
@Controller
public class AuditoriaController {

    private final AuditoriaRepository repositorio;

    public AuditoriaController(AuditoriaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @GetMapping("/auditoria")
    public String listar(Model model) {
        model.addAttribute("registos", repositorio.findTop2000ByOrderByDataHoraDescIdDesc());
        return "auditoria/lista";
    }
}
