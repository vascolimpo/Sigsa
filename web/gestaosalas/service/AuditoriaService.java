package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.Auditoria;
import com.uem.gestaosalas.repository.AuditoriaRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Unico sitio que grava o registo de auditoria. Uma falha ao gravar a auditoria nunca
 * impede a acao do utilizador: fica so no log do servidor.
 */
@Service
public class AuditoriaService {

    private static final Logger LOG = Logger.getLogger(AuditoriaService.class.getName());

    public static final int DIAS_A_GUARDAR = 400;

    private final AuditoriaRepository repositorio;

    // Quem esta bloqueado e continua a insistir nao pode encher a tabela: um registo por IP por minuto.
    private final ConcurrentHashMap<String, LocalDateTime> ultimoBloqueio = new ConcurrentHashMap<>();

    public AuditoriaService(AuditoriaRepository repositorio) {
        this.repositorio = repositorio;
    }

    public void registar(String accao, String utilizador, String ip, String detalhe, String resultado) {
        try {
            repositorio.save(new Auditoria(LocalDateTime.now(), utilizador, ip, accao, detalhe, resultado));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Nao foi possivel gravar a auditoria (" + accao + ")", e);
        }
    }

    /** Como registar(), mas no maximo uma vez por minuto para o mesmo IP (tentativas de login bloqueadas). */
    public void registarBloqueio(String utilizador, String ip, String detalhe) {
        String chave = ip == null ? "?" : ip;
        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime antes = ultimoBloqueio.get(chave);
        if (antes != null && Duration.between(antes, agora).toSeconds() < 60) {
            return;
        }
        ultimoBloqueio.put(chave, agora);
        if (ultimoBloqueio.size() > 5000) {
            ultimoBloqueio.clear();
        }
        registar("LOGIN_BLOQUEADO", utilizador, ip, detalhe, "RECUSADO");
    }

    /** De madrugada, apaga o que tem mais de DIAS_A_GUARDAR dias. */
    @Scheduled(cron = "0 40 3 * * *")
    public void limparAntigos() {
        try {
            repositorio.apagarAnterioresA(LocalDateTime.now().minusDays(DIAS_A_GUARDAR));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Nao foi possivel limpar a auditoria", e);
        }
    }
}
