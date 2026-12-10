package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.service.AuditoriaService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import java.security.Principal;

/** Pagina mostrada quando alguem abre uma area que nao lhe pertence (ex.: um administrador normal abre a Auditoria). */
@Controller
public class AcessoNegadoController {

    private final AuditoriaService auditoria;

    public AcessoNegadoController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    // Qualquer metodo: um POST recusado tambem e encaminhado para aqui com o mesmo metodo
    @RequestMapping("/acesso-negado")
    public String acessoNegado(Principal principal, HttpServletRequest request) {
        // O Spring Security encaminha para aqui; o endereco pedido fica neste atributo
        Object original = request.getAttribute("jakarta.servlet.forward.request_uri");
        String caminho = original != null ? original.toString() : "?";
        auditoria.registar("ACESSO_NEGADO", principal != null ? principal.getName() : null,
                request.getRemoteAddr(), "Tentou abrir " + caminho, "RECUSADO");
        return "acesso-negado";
    }
}
