package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.util.GeradorSegredos;
import com.uem.gestaosalas.model.Administrador;
import com.uem.gestaosalas.model.Papel;
import com.uem.gestaosalas.repository.AdministradorRepository;
import com.uem.gestaosalas.service.RecuperacaoSenhaService;
import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.HttpStatus;

import java.security.Principal;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.List;

@Controller
@RequestMapping("/administradores")
public class AdministradorController {

    /** Tamanho minimo de uma password nova. */

    private final AdministradorRepository administradorRepository;
    private final PasswordEncoder passwordEncoder;
    private final RecuperacaoSenhaService recuperacao;

    public AdministradorController(AdministradorRepository administradorRepository,
                                    PasswordEncoder passwordEncoder,
                                    RecuperacaoSenhaService recuperacao) {
        this.administradorRepository = administradorRepository;
        this.passwordEncoder = passwordEncoder;
        this.recuperacao = recuperacao;
    }

    @ModelAttribute("papeis")
    public Papel[] papeis() {
        return Papel.values();
    }

    /** Quantos masters activos ha, sem contar o administrador indicado. */
    private long mastersAtivosExcepto(Integer idExcluido) {
        return administradorRepository.findAll().stream()
                .filter(a -> Boolean.TRUE.equals(a.getAtivo()) && a.isMaster())
                .filter(a -> idExcluido == null || !idExcluido.equals(a.getId()))
                .count();
    }

    @GetMapping
    public String listar(Model model) {
        List<Administrador> administradores = administradorRepository.findAll();
        model.addAttribute("administradores", administradores);
        return "administradores/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        model.addAttribute("administrador", new Administrador());
        model.addAttribute("ehNovo", true);
        model.addAttribute("editaPropria", false);
        return "administradores/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Principal principal, Model model) {
        Administrador administrador = administradorRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Administrador não encontrado: " + id));
        model.addAttribute("administrador", administrador);
        model.addAttribute("ehNovo", false);
        model.addAttribute("editaPropria", principal != null && administrador.getUsername().equals(principal.getName()));
        return "administradores/formulario";
    }

    @PostMapping
    public String salvar(@Valid @ModelAttribute("administrador") Administrador administradorForm,
                          BindingResult resultado,
                          @RequestParam(required = false) String password,
                          @RequestParam(required = false) String confirmarPassword,
                          Principal principal,
                          Model model,
                          RedirectAttributes redirectAttributes) {

        boolean ehNovo = (administradorForm.getId() == null);

        // Um administrador novo tem sempre de definir password.
        // Ao editar, a password é opcional -- se ficar em branco,
        // mantém-se a password actual.
        if (ehNovo && (password == null || password.isBlank())) {
            resultado.rejectValue(null, "password.obrigatoria", "A password é obrigatória para um novo administrador.");
        }
        if (password != null && !password.isBlank() && !password.equals(confirmarPassword)) {
            resultado.rejectValue(null, "password.diferente", "As passwords não coincidem.");
        }

        if (password != null && !password.isBlank() && GeradorSegredos.validarSenha(password, null) != null) {
            resultado.rejectValue(null, "password.fraca", GeradorSegredos.validarSenha(password, null));
        }

        // A password nao pode ser igual ao nome de utilizador
        if (password != null && !password.isBlank() && administradorForm.getUsername() != null
                && password.trim().equalsIgnoreCase(administradorForm.getUsername().trim())) {
            resultado.rejectValue(null, "password.igual_utilizador",
                    "A password não pode ser igual ao nome de utilizador.");
        }

        // Nome de utilizador repetido (sem distinguir maiusculas de minusculas)
        if (administradorForm.getUsername() != null && !resultado.hasFieldErrors("username")) {
            String novoNome = administradorForm.getUsername().trim();
            boolean repetido = administradorRepository.findAll().stream()
                    .anyMatch(outro -> outro.getUsername() != null
                            && outro.getUsername().trim().equalsIgnoreCase(novoNome)
                            && !outro.getId().equals(administradorForm.getId()));
            if (repetido) {
                resultado.rejectValue("username", "username.duplicado", "Já existe um administrador com este nome de utilizador.");
            }
        }

        // Email (serve para recuperar a senha): obrigatorio num administrador novo, unico, sem espacos
        String email = administradorForm.getEmail() == null ? "" : administradorForm.getEmail().trim();
        administradorForm.setEmail(email.isEmpty() ? null : email.toLowerCase());
        if (ehNovo && administradorForm.getEmail() == null) {
            resultado.rejectValue("email", "email.obrigatorio",
                    "O email é obrigatório: é para onde vai o código de recuperação da senha.");
        }
        if (administradorForm.getEmail() != null && !resultado.hasFieldErrors("email")) {
            String novoEmail = administradorForm.getEmail();
            boolean repetido = administradorRepository.findAll().stream()
                    .anyMatch(outro -> outro.getEmail() != null
                            && outro.getEmail().trim().equalsIgnoreCase(novoEmail)
                            && !outro.getId().equals(administradorForm.getId()));
            if (repetido) {
                resultado.rejectValue("email", "email.duplicado", "Já existe um administrador com este email.");
            }
        }

        // Nao desactivar a propria conta nem o ultimo administrador activo
        if (!ehNovo && !Boolean.TRUE.equals(administradorForm.getAtivo())) {
            Administrador atual = administradorRepository.findById(administradorForm.getId()).orElse(null);
            if (atual != null && Boolean.TRUE.equals(atual.getAtivo())) {
                if (principal != null && atual.getUsername().equals(principal.getName())) {
                    resultado.reject("admin.propria", "Não pode desativar a sua própria conta com a sessão aberta.");
                } else {
                    long ativos = administradorRepository.findAll().stream()
                            .filter(a -> Boolean.TRUE.equals(a.getAtivo())).count();
                    if (ativos <= 1) {
                        resultado.reject("admin.ultimo", "Não é possível desativar o último administrador ativo.");
                    }
                }
            }
        }

        // Papel: o proprio nao se altera, e tem de haver sempre um master ativo
        if (administradorForm.getPapel() == null) {
            administradorForm.setPapel(Papel.ADMIN);
        }
        boolean editaPropria = false;
        if (!ehNovo) {
            Administrador atual = administradorRepository.findById(administradorForm.getId()).orElse(null);
            if (atual != null) {
                editaPropria = principal != null && atual.getUsername().equals(principal.getName());
                if (editaPropria && administradorForm.getPapel() != atual.getPapel()) {
                    resultado.reject("admin.papel.proprio", "Não pode alterar o seu próprio papel. Peça a outro master.");
                }
                boolean deixaDeSerMasterAtivo = atual.isMaster() && Boolean.TRUE.equals(atual.getAtivo())
                        && (administradorForm.getPapel() != Papel.MASTER || !Boolean.TRUE.equals(administradorForm.getAtivo()));
                if (deixaDeSerMasterAtivo && mastersAtivosExcepto(atual.getId()) == 0) {
                    resultado.reject("admin.ultimo.master", "Tem de existir sempre pelo menos um master ativo.");
                }
            }
        }

        if (resultado.hasErrors()) {
            model.addAttribute("ehNovo", ehNovo);
            model.addAttribute("editaPropria", editaPropria);
            return "administradores/formulario";
        }

        Administrador administrador;
        if (ehNovo) {
            administrador = administradorForm;
        } else {
            // Carrega o registo existente da base de dados, para não
            // perdermos o password_hash actual caso a password fique
            // em branco no formulário.
            administrador = administradorRepository.findById(administradorForm.getId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            administrador.setUsername(administradorForm.getUsername());
            administrador.setNomeCompleto(administradorForm.getNomeCompleto());
            administrador.setEmail(administradorForm.getEmail());
            administrador.setAtivo(administradorForm.getAtivo());
            administrador.setPapel(administradorForm.getPapel());
        }

        if (password != null && !password.isBlank()) {
            administrador.setPasswordHash(passwordEncoder.encode(password));
        }

        try {
            administradorRepository.save(administrador);
        } catch (DataIntegrityViolationException e) {
            resultado.reject("admin.duplicado", "Já existe um administrador com este nome de utilizador ou email.");
            model.addAttribute("ehNovo", ehNovo);
            model.addAttribute("editaPropria", editaPropria);
            return "administradores/formulario";
        }
        redirectAttributes.addFlashAttribute("mensagem", "Administrador guardado com sucesso.");
        return "redirect:/administradores";
    }

    /**
     * O master repoe a senha de um administrador: gera uma senha temporaria, mostrada uma unica vez
     * (flash), que o administrador tem de trocar no primeiro acesso. Nao serve para masters: esses
     * recuperam a senha pelo codigo enviado por email ("Esqueci a palavra-passe").
     */
    @PostMapping("/{id}/repor-senha")
    public String reporSenha(@PathVariable Integer id, Principal principal, RedirectAttributes redirectAttributes) {
        Administrador alvo = administradorRepository.findById(id).orElse(null);
        if (alvo == null) {
            redirectAttributes.addFlashAttribute("erro", "Administrador não encontrado.");
            return "redirect:/administradores";
        }
        if (alvo.isMaster()) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível repor a senha de um master aqui. Um master recupera a senha pelo código "
                            + "enviado por email (\"Esqueci a palavra-passe\" no ecrã de entrada).");
            return "redirect:/administradores";
        }
        String temporaria = recuperacao.reporSenha(alvo);
        redirectAttributes.addFlashAttribute("senhaTemporaria", temporaria);
        redirectAttributes.addFlashAttribute("utilizadorRepos", alvo.getUsername());
        return "redirect:/administradores";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, Principal principal, RedirectAttributes redirectAttributes) {
        long totalAtivos = administradorRepository.findAll().stream()
                .filter(a -> Boolean.TRUE.equals(a.getAtivo()))
                .count();

        Administrador aRemover = administradorRepository.findById(id).orElse(null);

        if (aRemover != null && principal != null && aRemover.getUsername().equals(principal.getName())) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não pode remover a sua própria conta com a sessão aberta. Peça a outro administrador.");
            return "redirect:/administradores";
        }

        if (aRemover != null && Boolean.TRUE.equals(aRemover.getAtivo()) && totalAtivos <= 1) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover o último administrador ativo -- ninguém mais conseguiria entrar no sistema.");
            return "redirect:/administradores";
        }

        if (aRemover != null && aRemover.isMaster() && Boolean.TRUE.equals(aRemover.getAtivo())
                && mastersAtivosExcepto(aRemover.getId()) == 0) {
            redirectAttributes.addFlashAttribute("erro",
                    "Não é possível remover o último master ativo. Crie ou promova outro master primeiro.");
            return "redirect:/administradores";
        }

        administradorRepository.deleteById(id);
        redirectAttributes.addFlashAttribute("mensagem", "Administrador removido.");
        return "redirect:/administradores";
    }
}