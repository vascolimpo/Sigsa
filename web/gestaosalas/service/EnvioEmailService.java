package com.uem.gestaosalas.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Envia os emails do sistema. Corre em segundo plano (@Async): quem pede um codigo recebe
 * sempre a resposta no mesmo tempo, exista a conta ou nao. Uma falha no envio nunca
 * impede o pedido: fica so no log do servidor.
 */
@Service
public class EnvioEmailService {

    private static final Logger LOG = Logger.getLogger(EnvioEmailService.class.getName());

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final ObjectProvider<JavaMailSender> emissor;
    private final String remetente;
    private final boolean modoTeste;
    private final AuditoriaService auditoria;

    public EnvioEmailService(ObjectProvider<JavaMailSender> emissor,
                             @Value("${recuperacao.remetente:}") String remetente,
                             @Value("${spring.mail.username:}") String utilizadorSmtp,
                             @Value("${recuperacao.modo-teste:false}") boolean modoTeste,
                             AuditoriaService auditoria) {
        this.auditoria = auditoria;
        this.emissor = emissor;
        this.remetente = remetente != null && !remetente.isBlank() ? remetente.trim() : utilizadorSmtp;
        this.modoTeste = modoTeste;
    }

    @Async
    public void enviarCodigo(String para, String nome, String codigo, int validadeMinutos,
                             String username, String ip) {
        if (modoTeste) {
            // So para desenvolvimento, sem SMTP: o codigo aparece na consola do servidor.
            LOG.info("[MODO DE TESTE] Código de recuperação para " + para + ": " + codigo);
            auditoria.registar("RECUP_EMAIL", username, ip, "Modo de teste: código só na consola", "TESTE");
            return;
        }
        String texto = "Olá, " + nome + ".\n\n"
                + "O seu código para recuperar a palavra-passe do SIGSA é:\n\n"
                + "    " + codigo + "\n\n"
                + "É válido durante " + validadeMinutos + " minutos e só pode ser usado uma vez. "
                + "Tem 3 tentativas.\n\n"
                + "Se não pediu este código, ignore esta mensagem: a sua palavra-passe não foi alterada.\n\n"
                + "SIGSA — Faculdade de Engenharia, UEM";
        // Assunto diferente em cada pedido: evita que o Gmail agrupe/esconda mensagens repetidas.
        String assunto = "SIGSA: o seu código é " + codigo + " (" + LocalTime.now().format(HORA) + ")";
        String erro = enviar(para, assunto, texto);
        boolean segunda = false;
        if (erro != null && !erro.startsWith("SMTP não configurado")) {
            // Falha passageira (por exemplo, a rede oscilou): uma segunda tentativa depois de 2 s.
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            String primeira = erro;
            erro = enviar(para, assunto, texto);
            segunda = true;
            if (erro != null) {
                erro = erro + " (1.ª tentativa: " + primeira + ")";
            }
        }
        if (erro == null) {
            auditoria.registar("RECUP_EMAIL", username, ip,
                    segunda ? "Email entregue ao servidor SMTP (na 2.ª tentativa)" : "Email entregue ao servidor SMTP",
                    "OK");
        } else {
            auditoria.registar("RECUP_EMAIL", username, ip, cortar("Falha no envio: " + erro, 200), "ERRO");
        }
    }

    @Async
    public void enviarAviso(String para, String nome, String assunto, String mensagem) {
        if (modoTeste) {
            LOG.info("[MODO DE TESTE] Aviso para " + para + ": " + assunto);
            return;
        }
        enviar(para, assunto, "Olá, " + nome + ".\n\n" + mensagem
                + "\n\nSe não foi você, fale com o administrador do sistema.\n\nSIGSA — Faculdade de Engenharia, UEM");
    }

    /** Devolve null se o servidor SMTP aceitou a mensagem, ou o motivo da falha. */
    private String enviar(String para, String assunto, String texto) {
        JavaMailSender e = emissor.getIfAvailable();
        if (e == null) {
            LOG.warning("Email não enviado: o SMTP não está configurado (spring.mail.host).");
            return "SMTP não configurado (spring.mail.host)";
        }
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            if (remetente != null && !remetente.isBlank()) {
                m.setFrom(remetente);
            }
            m.setTo(para);
            m.setSubject(assunto);
            m.setText(texto);
            e.send(m);
            return null;
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "Não foi possível enviar o email para " + para, ex);
            Throwable causa = ex;
            while (causa.getCause() != null) {
                causa = causa.getCause();
            }
            return causa.getClass().getSimpleName() + ": " + causa.getMessage();
        }
    }

    private static String cortar(String t, int max) {
        return t == null ? "" : (t.length() <= max ? t : t.substring(0, max));
    }
}
