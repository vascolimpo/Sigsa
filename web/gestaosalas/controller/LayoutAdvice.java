package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Administrador;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.repository.AdministradorRepository;
import com.uem.gestaosalas.repository.EstadoSalaRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Dados comuns a todas as paginas com a barra lateral e a barra de topo:
 * tema escolhido por este utilizador, quem esta autenticado e quantos dispositivos estao ligados.
 * So corre nos controladores de paginas (nunca nas rotas do ESP32).
 */
@ControllerAdvice(assignableTypes = {
        DashboardController.class, DocenteController.class, DisciplinaController.class, CursoController.class,
        SalaController.class, DepartamentoController.class, HorarioController.class, ReservaController.class, DeslocamentoController.class,
        HistoricoController.class, AdministradorController.class, LoginController.class,
        AuditoriaController.class, PerfilController.class, AcessoNegadoController.class
})
public class LayoutAdvice {

    /** Mesma regra do painel: sem sinal ha mais de 90 s = dispositivo desligado. */
    private static final long SEGUNDOS_OFFLINE = 90;

    public static final class Layout {
        private final String tema;
        private final String temaPref;
        private final String username;
        private final String nome;
        private final String iniciais;
        private final int ligados;
        private final int total;
        private final String sincronizacao;
        private final String estadoDispositivos;
        private final boolean master;
        private final String papelTexto;

        Layout(String tema, String temaPref, String username, String nome, String iniciais, int ligados, int total,
               String sincronizacao, String estadoDispositivos, boolean master, String papelTexto) {
            this.tema = tema;
            this.temaPref = temaPref;
            this.username = username;
            this.nome = nome;
            this.iniciais = iniciais;
            this.ligados = ligados;
            this.total = total;
            this.sincronizacao = sincronizacao;
            this.estadoDispositivos = estadoDispositivos;
            this.master = master;
            this.papelTexto = papelTexto;
        }

        public String getTema() { return tema; }
        /** O que o utilizador escolheu: claro, escuro ou auto. */
        public String getTemaPref() { return temaPref; }
        public String getUsername() { return username; }
        public String getNome() { return nome; }
        public String getIniciais() { return iniciais; }
        public int getLigados() { return ligados; }
        public int getTotal() { return total; }
        public String getSincronizacao() { return sincronizacao; }
        /** ok (todos ligados), parcial, nenhum ou sem (nao ha dispositivos). */
        public String getEstadoDispositivos() { return estadoDispositivos; }
        /** True se o utilizador e master (ve Administradores e Auditoria). */
        public boolean isMaster() { return master; }
        public String getPapelTexto() { return papelTexto; }
    }

    private final AdministradorRepository administradorRepository;
    private final EstadoSalaRepository estadoSalaRepository;

    public LayoutAdvice(AdministradorRepository administradorRepository, EstadoSalaRepository estadoSalaRepository) {
        this.administradorRepository = administradorRepository;
        this.estadoSalaRepository = estadoSalaRepository;
    }

    @ModelAttribute("layout")
    public Layout layout(Principal principal, HttpServletRequest request) {
        String username = principal != null ? principal.getName() : null;
        String nome = username;
        boolean master = false;
        String papelTexto = "Administrador";
        if (username != null) {
            Administrador admin = administradorRepository.findByUsername(username).orElse(null);
            if (admin != null) {
                if (admin.getNomeCompleto() != null && !admin.getNomeCompleto().isBlank()) {
                    nome = admin.getNomeCompleto();
                }
                master = admin.isMaster();
                papelTexto = admin.getPapel().getRotulo();
            }
        }

        String tema = "claro";
        String temaPref = "claro";
        if (username != null && request.getCookies() != null) {
            String nomeCookie = nomeDoCookie(username);
            for (Cookie c : request.getCookies()) {
                if (nomeCookie.equals(c.getName())) {
                    if ("escuro".equals(c.getValue())) { tema = "escuro"; temaPref = "escuro"; }
                    else if ("auto".equals(c.getValue())) { temaPref = "auto"; }
                }
            }
            if ("auto".equals(temaPref)) {
                // resultado do "automático" guardado pelo JavaScript na visita anterior
                String nomeRes = nomeDoCookie(username).replace("gs_tema_", "gs_temares_");
                for (Cookie c : request.getCookies()) {
                    if (nomeRes.equals(c.getName()) && "escuro".equals(c.getValue())) { tema = "escuro"; }
                }
            }
        }

        int total = 0, ligados = 0;
        LocalDateTime ultimo = null;
        LocalDateTime agora = LocalDateTime.now();
        if (username != null) {
            for (EstadoSala e : estadoSalaRepository.findAll()) {
                total++;
                LocalDateTime hb = e.getUltimoHeartbeat();
                if (hb != null) {
                    if (ultimo == null || hb.isAfter(ultimo)) {
                        ultimo = hb;
                    }
                    if (hb.isAfter(agora.minusSeconds(SEGUNDOS_OFFLINE))) {
                        ligados++;
                    }
                }
            }
        }
        String sincronizacao = "—";
        if (ultimo != null) {
            sincronizacao = ultimo.toLocalDate().equals(LocalDate.now())
                    ? ultimo.format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                    : ultimo.format(DateTimeFormatter.ofPattern("dd/MM HH:mm"));
        }
        String estado = total == 0 ? "sem" : (ligados == total ? "ok" : (ligados == 0 ? "nenhum" : "parcial"));
        return new Layout(tema, temaPref, username, nome, iniciais(nome), ligados, total, sincronizacao, estado, master, papelTexto);
    }

    /** Cookie do tema deste utilizador; o JavaScript usa exactamente o mesmo nome. */
    static String nomeDoCookie(String username) {
        return "gs_tema_" + username.replaceAll("[^A-Za-z0-9_]", "_");
    }

    static String iniciais(String nome) {
        if (nome == null || nome.isBlank()) {
            return "";
        }
        String[] partes = nome.trim().split("\\s+");
        String a = partes[0].substring(0, 1);
        String b = partes.length > 1 ? partes[partes.length - 1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }
}
