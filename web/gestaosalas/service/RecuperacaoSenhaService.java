package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.Administrador;
import com.uem.gestaosalas.model.CodigoRecuperacao;
import com.uem.gestaosalas.repository.AdministradorRepository;
import com.uem.gestaosalas.repository.CodigoRecuperacaoRepository;
import com.uem.gestaosalas.util.GeradorSegredos;
import com.uem.gestaosalas.util.RegrasCodigo;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Recuperacao de senha por codigo (OTP) enviado por email, e reposicao de senha pelo master.
 *
 * Regras: codigo de 6 digitos, valido 10 minutos, uso unico, 3 tentativas erradas por codigo;
 * no maximo 1 pedido por minuto e 5 por hora por conta (e 10 por hora por IP). So se guarda o
 * hash do codigo. A resposta ao pedido e igual exista a conta ou nao.
 */
@Service
public class RecuperacaoSenhaService {

    private static final Logger LOG = Logger.getLogger(RecuperacaoSenhaService.class.getName());

    public static final int DIGITOS = 6;
    public static final int VALIDADE_MINUTOS = 10;
    public static final int MAX_TENTATIVAS = 3;
    public static final int INTERVALO_SEGUNDOS = 60;
    public static final int MAX_PEDIDOS_CONTA_HORA = 5;
    public static final int MAX_PEDIDOS_IP_HORA = 10;
    public static final int TAMANHO_SENHA_TEMPORARIA = 10;

    public enum Resultado { OK, SENHA_INVALIDA, CODIGO_INVALIDO, CODIGO_ESGOTADO }

    /** O que a pagina mostra ao utilizador. */
    public record Resposta(Resultado resultado, String mensagem) { }

    private static final String MSG_CODIGO_INVALIDO = "Código incorrecto ou expirado. Peça um novo código.";

    private final AdministradorRepository administradores;
    private final CodigoRecuperacaoRepository codigos;
    private final PasswordEncoder encoder;
    private final EnvioEmailService email;
    private final AuditoriaService auditoria;
    private final LimiteTentativas limiteLogin;
    private final SecureRandom random = new SecureRandom();

    public RecuperacaoSenhaService(AdministradorRepository administradores, CodigoRecuperacaoRepository codigos,
                                   PasswordEncoder encoder, EnvioEmailService email, AuditoriaService auditoria,
                                   LimiteTentativas limiteLogin) {
        this.administradores = administradores;
        this.codigos = codigos;
        this.encoder = encoder;
        this.email = email;
        this.auditoria = auditoria;
        this.limiteLogin = limiteLogin;
    }

    // ------------------------------------------------------------------ 1. pedir o codigo

    /** Envia um codigo para o email da conta. Nao devolve nada: a resposta e sempre a mesma. */
    @Transactional
    public void pedirCodigo(String identificador, String ip) {
        String id = identificador == null ? "" : identificador.trim();
        Administrador a = procurar(id).orElse(null);
        LocalDateTime agora = LocalDateTime.now();

        if (a == null || !Boolean.TRUE.equals(a.getAtivo()) || a.getEmail() == null || a.getEmail().isBlank()) {
            encoder.encode("000000"); // gasta tempo parecido ao caso normal
            auditoria.registar("RECUP_PEDIDO", cortar(id, 60), ip,
                    "Pedido recusado: conta inexistente, inactiva ou sem email", "RECUSADO");
            return;
        }

        LocalDateTime umaHoraAtras = agora.minusHours(1);
        Optional<CodigoRecuperacao> ultimo = codigos.findFirstByAdministradorIdOrderByCriadoEmDesc(a.getId());
        if (ultimo.isPresent()
                && Duration.between(ultimo.get().getCriadoEm(), agora).getSeconds() < INTERVALO_SEGUNDOS) {
            auditoria.registar("RECUP_PEDIDO", a.getUsername(), ip,
                    "Pedido recusado: novo pedido antes de " + INTERVALO_SEGUNDOS + " s", "RECUSADO");
            return;
        }
        if (codigos.countByAdministradorIdAndCriadoEmAfter(a.getId(), umaHoraAtras) >= MAX_PEDIDOS_CONTA_HORA
                || (ip != null && codigos.countByIpPedidoAndCriadoEmAfter(ip, umaHoraAtras) >= MAX_PEDIDOS_IP_HORA)) {
            auditoria.registar("RECUP_PEDIDO", a.getUsername(), ip,
                    "Pedido recusado: demasiados pedidos na última hora", "RECUSADO");
            return;
        }

        String codigo = GeradorSegredos.codigoNumerico(random, DIGITOS);
        codigos.invalidarActivos(a.getId(), agora);
        codigos.save(new CodigoRecuperacao(a.getId(), encoder.encode(codigo), agora,
                agora.plusMinutes(VALIDADE_MINUTOS), ip));
        email.enviarCodigo(a.getEmail(), a.getNomeCompleto(), codigo, VALIDADE_MINUTOS, a.getUsername(), ip);
        auditoria.registar("RECUP_PEDIDO", a.getUsername(), ip, "Código enviado para o email registado", "OK");
    }

    // ------------------------------------------------------------------ 2. codigo + nova senha

    @Transactional
    public Resposta concluir(String identificador, String codigo, String novaSenha, String confirmar, String ip) {
        String id = identificador == null ? "" : identificador.trim();
        // A senha e verificada antes de procurar a conta: assim a mensagem nunca revela se a conta ou o codigo existem.
        if (novaSenha == null || !novaSenha.equals(confirmar)) {
            return new Resposta(Resultado.SENHA_INVALIDA, "As duas senhas não são iguais.");
        }
        String erroSenha = GeradorSegredos.validarSenha(novaSenha, id);
        if (erroSenha != null) {
            return new Resposta(Resultado.SENHA_INVALIDA, erroSenha);
        }

        Administrador a = procurar(id).orElse(null);
        LocalDateTime agora = LocalDateTime.now();

        if (a == null || !Boolean.TRUE.equals(a.getAtivo())) {
            encoder.matches("000000", encoder.encode("000000")); // tempo parecido
            auditoria.registar("RECUP_CODIGO", cortar(id, 60), ip, "Código recusado: conta inexistente ou inactiva",
                    "RECUSADO");
            return new Resposta(Resultado.CODIGO_INVALIDO, MSG_CODIGO_INVALIDO);
        }

        String limpo = codigo == null ? "" : codigo.replaceAll("\\s", "");
        CodigoRecuperacao c = codigos.findFirstByAdministradorIdAndUsadoEmIsNullOrderByCriadoEmDesc(a.getId())
                .orElse(null);
        if (c == null) {
            encoder.matches(limpo, encoder.encode("000000")); // tempo parecido
            auditoria.registar("RECUP_CODIGO", a.getUsername(), ip, "Código recusado: não há código activo",
                    "RECUSADO");
            return new Resposta(Resultado.CODIGO_INVALIDO, MSG_CODIGO_INVALIDO);
        }

        boolean certo = limpo.matches("\\d{" + DIGITOS + "}") && encoder.matches(limpo, c.getCodigoHash());
        RegrasCodigo.Estado estado = RegrasCodigo.avaliar(agora, c.getExpiraEm(), c.getUsadoEm(),
                c.getTentativas(), MAX_TENTATIVAS, certo);

        if (estado == RegrasCodigo.Estado.OK) {
                a.setPasswordHash(encoder.encode(novaSenha));
                a.setDeveMudarSenha(false);
                administradores.save(a);
                codigos.invalidarActivos(a.getId(), agora);
                limiteLogin.registarSucesso(ip, a.getUsername());
                auditoria.registar("RECUP_CONCLUIDA", a.getUsername(), ip, "Senha alterada com código por email",
                        "OK");
                if (a.getEmail() != null && !a.getEmail().isBlank()) {
                    email.enviarAviso(a.getEmail(), a.getNomeCompleto(), "SIGSA: a sua palavra-passe foi alterada",
                            "A palavra-passe da sua conta foi alterada agora, através da recuperação por código.");
                }
                return new Resposta(Resultado.OK, "Palavra-passe alterada.");
        }
        if (estado == RegrasCodigo.Estado.ERRADO) {
                c.setTentativas(c.getTentativas() + 1);
                codigos.save(c);
                int restam = MAX_TENTATIVAS - c.getTentativas();
                auditoria.registar("RECUP_CODIGO", a.getUsername(), ip,
                        "Código errado (" + c.getTentativas() + "/" + MAX_TENTATIVAS + ")", "RECUSADO");
                return new Resposta(Resultado.CODIGO_INVALIDO,
                        "Código incorrecto. Ainda tem " + restam + (restam == 1 ? " tentativa." : " tentativas."));
        }
        if (estado == RegrasCodigo.Estado.ESGOTADO) {
                c.setTentativas(c.getTentativas() + 1);
                c.setUsadoEm(agora);
                codigos.save(c);
                auditoria.registar("RECUP_CODIGO", a.getUsername(), ip,
                        "Código errado: tentativas esgotadas, código invalidado", "RECUSADO");
                return new Resposta(Resultado.CODIGO_ESGOTADO,
                        "Falhou " + MAX_TENTATIVAS + " vezes. O código foi anulado: peça um novo código.");
        }
        // EXPIRADO ou INVALIDO
        if (c.getUsadoEm() == null) {
            c.setUsadoEm(agora);
            codigos.save(c);
        }
        auditoria.registar("RECUP_CODIGO", a.getUsername(), ip,
                "Código recusado: " + estado.name().toLowerCase(), "RECUSADO");
        return new Resposta(Resultado.CODIGO_INVALIDO, MSG_CODIGO_INVALIDO);
    }

    // ------------------------------------------------------------------ reposicao pelo master

    /**
     * Gera uma senha temporaria para o administrador (que a tem de trocar no primeiro acesso).
     * Devolve a senha em claro, para o master a ver uma unica vez. A verificacao de quem pode
     * repor a senha de quem e feita no controlador.
     */
    @Transactional
    public String reporSenha(Administrador alvo) {
        String temporaria = GeradorSegredos.senhaTemporaria(random, TAMANHO_SENHA_TEMPORARIA);
        alvo.setPasswordHash(encoder.encode(temporaria));
        alvo.setDeveMudarSenha(true);
        administradores.save(alvo);
        codigos.invalidarActivos(alvo.getId(), LocalDateTime.now());
        if (alvo.getEmail() != null && !alvo.getEmail().isBlank()) {
            email.enviarAviso(alvo.getEmail(), alvo.getNomeCompleto(), "SIGSA: a sua palavra-passe foi reposta",
                    "O master repôs a palavra-passe da sua conta. Peça-lha e defina uma nova no primeiro acesso.");
        }
        return temporaria;
    }

    // ------------------------------------------------------------------ limpeza

    /** De madrugada, apaga os codigos que expiraram ha mais de um dia. */
    @Scheduled(cron = "0 50 3 * * *")
    public void limparExpirados() {
        try {
            codigos.apagarExpiradosAntesDe(LocalDateTime.now().minusDays(1));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Nao foi possivel limpar os codigos de recuperacao", e);
        }
    }

    // ------------------------------------------------------------------

    private Optional<Administrador> procurar(String id) {
        if (id.isEmpty()) {
            return Optional.empty();
        }
        return id.contains("@") ? administradores.findByEmailIgnoreCase(id) : administradores.findByUsername(id);
    }

    private static String cortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
