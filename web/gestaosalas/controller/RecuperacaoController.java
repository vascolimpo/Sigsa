package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.service.RecuperacaoSenhaService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * "Esqueci a palavra-passe", em dois passos e sem login:
 *  1. /recuperar         : escreve o utilizador (ou o email) e o servidor envia um codigo para o email da conta;
 *  2. /recuperar/codigo  : escreve o codigo e a nova senha.
 * O utilizador escrito no passo 1 fica na sessao, por isso o passo 2 nao o volta a pedir.
 * A pagina do passo 2 diz sempre a mesma coisa, exista a conta ou nao.
 */
@Controller
@RequestMapping("/recuperar")
public class RecuperacaoController {

    private static final String SESSAO_IDENTIFICADOR = "recuperacao.identificador";

    private final RecuperacaoSenhaService servico;

    public RecuperacaoController(RecuperacaoSenhaService servico) {
        this.servico = servico;
    }

    @GetMapping
    public String formPedir() {
        return "recuperar";
    }

    @PostMapping
    public String pedir(@RequestParam(required = false) String identificador,
                        HttpServletRequest pedido, HttpSession sessao) {
        String id = identificador == null ? "" : identificador.trim();
        if (id.isEmpty()) {
            return "redirect:/recuperar";
        }
        servico.pedirCodigo(id, pedido.getRemoteAddr());
        sessao.setAttribute(SESSAO_IDENTIFICADOR, id);
        return "redirect:/recuperar/codigo";
    }

    @GetMapping("/codigo")
    public String formCodigo(HttpSession sessao, Model model) {
        if (sessao.getAttribute(SESSAO_IDENTIFICADOR) == null) {
            return "redirect:/recuperar";
        }
        preencher(model);
        return "recuperar-codigo";
    }

    @PostMapping("/codigo")
    public String concluir(@RequestParam(required = false) String codigo,
                           @RequestParam(required = false) String novaSenha,
                           @RequestParam(required = false) String confirmarSenha,
                           HttpServletRequest pedido, HttpSession sessao, Model model) {
        Object id = sessao.getAttribute(SESSAO_IDENTIFICADOR);
        if (id == null) {
            return "redirect:/recuperar";
        }
        RecuperacaoSenhaService.Resposta r = servico.concluir(id.toString(), codigo, novaSenha, confirmarSenha,
                pedido.getRemoteAddr());
        if (r.resultado() == RecuperacaoSenhaService.Resultado.OK) {
            sessao.removeAttribute(SESSAO_IDENTIFICADOR);
            return "redirect:/login?recuperada";
        }
        preencher(model);
        model.addAttribute("erro", r.mensagem());
        model.addAttribute("pedirNovo", r.resultado() == RecuperacaoSenhaService.Resultado.CODIGO_ESGOTADO
                || r.resultado() == RecuperacaoSenhaService.Resultado.CODIGO_INVALIDO);
        return "recuperar-codigo";
    }

    private void preencher(Model model) {
        model.addAttribute("validade", RecuperacaoSenhaService.VALIDADE_MINUTOS);
        model.addAttribute("maxTentativas", RecuperacaoSenhaService.MAX_TENTATIVAS);
    }
}
