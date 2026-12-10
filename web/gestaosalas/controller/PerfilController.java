package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Administrador;
import com.uem.gestaosalas.model.Auditoria;
import com.uem.gestaosalas.repository.AdministradorRepository;
import com.uem.gestaosalas.repository.AuditoriaRepository;
import com.uem.gestaosalas.util.GeradorSegredos;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * "O meu perfil": cada administrador (master ou nao) so mexe nos SEUS dados.
 * O utilizador identificado e sempre o da sessao (Principal), nunca um id vindo do formulario,
 * por isso nao ha forma de editar a conta de outra pessoa por aqui.
 */
@Controller
@RequestMapping("/perfil")
public class PerfilController {

    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final AdministradorRepository administradorRepository;
    private final AuditoriaRepository auditoriaRepository;
    private final PasswordEncoder passwordEncoder;

    public PerfilController(AdministradorRepository administradorRepository,
                            AuditoriaRepository auditoriaRepository,
                            PasswordEncoder passwordEncoder) {
        this.administradorRepository = administradorRepository;
        this.auditoriaRepository = auditoriaRepository;
        this.passwordEncoder = passwordEncoder;
    }

    private Administrador doUtilizador(Principal principal) {
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return administradorRepository.findByUsername(principal.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private void preencher(Model model, Administrador admin) {
        model.addAttribute("perfil", admin);
        // O segundo login mais recente e o da sessao anterior (o primeiro e este mesmo)
        List<Auditoria> logins = auditoriaRepository
                .findTop2ByUtilizadorAndAccaoOrderByDataHoraDesc(admin.getUsername(), "LOGIN");
        if (logins.size() > 1) {
            Auditoria anterior = logins.get(1);
            model.addAttribute("ultimoAcesso", anterior.getDataHora().format(DATA_HORA)
                    + (anterior.getIp() != null ? " (IP " + anterior.getIp() + ")" : ""));
        }
    }

    @GetMapping
    public String ver(Principal principal, Model model) {
        Administrador admin = doUtilizador(principal);
        preencher(model, admin);
        model.addAttribute("nomeCompleto", admin.getNomeCompleto());
        return "perfil";
    }

    @PostMapping("/dados")
    public String guardarDados(@RequestParam(required = false) String nomeCompleto,
                               Principal principal, Model model, RedirectAttributes redirectAttributes) {
        Administrador admin = doUtilizador(principal);
        String nome = nomeCompleto == null ? "" : nomeCompleto.trim();
        if (nome.isEmpty()) {
            preencher(model, admin);
            model.addAttribute("nomeCompleto", nomeCompleto);
            model.addAttribute("erroDados", "Escreva o seu nome completo.");
            return "perfil";
        }
        if (nome.length() > 150) {
            preencher(model, admin);
            model.addAttribute("nomeCompleto", nomeCompleto);
            model.addAttribute("erroDados", "O nome pode ter no máximo 150 caracteres.");
            return "perfil";
        }
        admin.setNomeCompleto(nome);
        administradorRepository.save(admin);
        redirectAttributes.addFlashAttribute("mensagemDados", "Dados guardados.");
        return "redirect:/perfil";
    }

    @PostMapping("/senha")
    public String guardarSenha(@RequestParam(required = false) String senhaAtual,
                               @RequestParam(required = false) String novaSenha,
                               @RequestParam(required = false) String confirmarSenha,
                               Principal principal, Model model, RedirectAttributes redirectAttributes) {
        Administrador admin = doUtilizador(principal);
        String erro = null;
        if (senhaAtual == null || senhaAtual.isEmpty()
                || !passwordEncoder.matches(senhaAtual, admin.getPasswordHash())) {
            erro = "A senha atual não está certa.";
        } else if (GeradorSegredos.validarSenha(novaSenha, null) != null) {
            erro = GeradorSegredos.validarSenha(novaSenha, null);
        } else if (!novaSenha.equals(confirmarSenha)) {
            erro = "As duas senhas novas não são iguais.";
        } else if (novaSenha.equals(senhaAtual)) {
            erro = "Escolha uma senha diferente da atual.";
        } else if (novaSenha.trim().equalsIgnoreCase(admin.getUsername())) {
            erro = "A senha não pode ser igual ao nome de utilizador.";
        }
        if (erro != null) {
            preencher(model, admin);
            model.addAttribute("nomeCompleto", admin.getNomeCompleto());
            model.addAttribute("erroSenha", erro);
            return "perfil";
        }
        admin.setPasswordHash(passwordEncoder.encode(novaSenha));
        administradorRepository.save(admin);
        redirectAttributes.addFlashAttribute("mensagemSenha", "Senha alterada. Use a nova na próxima vez que entrar.");
        return "redirect:/perfil";
    }

    /** Pagina de quem recebeu uma senha temporaria do master: so pode definir a nova senha. */
    @GetMapping("/trocar-senha")
    public String formTrocarSenha(Principal principal) {
        Administrador admin = doUtilizador(principal);
        if (!Boolean.TRUE.equals(admin.getDeveMudarSenha())) {
            return "redirect:/";
        }
        return "trocar-senha";
    }

    @PostMapping("/trocar-senha")
    public String trocarSenha(@RequestParam(required = false) String novaSenha,
                              @RequestParam(required = false) String confirmarSenha,
                              Principal principal, Model model) {
        Administrador admin = doUtilizador(principal);
        if (!Boolean.TRUE.equals(admin.getDeveMudarSenha())) {
            return "redirect:/";
        }
        String erro = null;
        if (novaSenha == null || !novaSenha.equals(confirmarSenha)) {
            erro = "As duas senhas não são iguais.";
        } else {
            erro = GeradorSegredos.validarSenha(novaSenha, admin.getUsername());
        }
        if (erro == null && passwordEncoder.matches(novaSenha, admin.getPasswordHash())) {
            erro = "Escolha uma senha diferente da temporária.";
        }
        if (erro != null) {
            model.addAttribute("erro", erro);
            return "trocar-senha";
        }
        admin.setPasswordHash(passwordEncoder.encode(novaSenha));
        admin.setDeveMudarSenha(false);
        administradorRepository.save(admin);
        return "redirect:/";
    }
}
