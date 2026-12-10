package com.uem.gestaosalas.service;

import com.uem.gestaosalas.util.UidRfid;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Pedido de leitura de cartao feito pelo administrador no formulario de docente.
 *
 * So existe um pedido activo de cada vez (ha um unico leitor, no gabinete).
 * O leitor envia sempre o UID; este servico decide se o aceita: so conta se
 * houver um pedido a aguardar e dentro do prazo. Um toque sem pedido e ignorado.
 * Fica em memoria: se o servidor reiniciar, o administrador clica outra vez.
 */
@Service
public class LeituraCartaoService {

    public static final int SEGUNDOS = 60;

    public enum Resultado { LIDO, IGNORADO }

    public enum Fase { AGUARDA, LIDO, EXPIRADO, INEXISTENTE }

    public record Estado(Fase fase, long segundosRestantes, String uid) {
        public Fase getFase() { return fase; }
        public long getSegundosRestantes() { return segundosRestantes; }
        public String getUid() { return uid; }
    }

    private String token;
    private LocalDateTime inicio;
    private String uid;

    /** Abre um pedido novo (substitui o anterior) e devolve o seu identificador. */
    public synchronized String iniciar(LocalDateTime agora) {
        this.token = UUID.randomUUID().toString();
        this.inicio = agora;
        this.uid = null;
        return token;
    }

    /** Chamado pelo leitor do gabinete sempre que passa um cartao. */
    public synchronized Resultado registarLeitura(String uidLido, LocalDateTime agora) {
        String normalizado = UidRfid.normalizar(uidLido);
        if (normalizado == null || token == null || uid != null || expirou(agora)) {
            return Resultado.IGNORADO;
        }
        this.uid = normalizado;
        return Resultado.LIDO;
    }

    public synchronized Estado estado(String tokenPedido, LocalDateTime agora) {
        if (tokenPedido == null || token == null || !token.equals(tokenPedido)) {
            return new Estado(Fase.INEXISTENTE, 0, null);
        }
        if (uid != null) {
            return new Estado(Fase.LIDO, 0, uid);
        }
        if (expirou(agora)) {
            return new Estado(Fase.EXPIRADO, 0, null);
        }
        long restantes = SEGUNDOS - Duration.between(inicio, agora).toSeconds();
        return new Estado(Fase.AGUARDA, Math.max(restantes, 1), null);
    }

    public synchronized void cancelar(String tokenPedido) {
        if (token != null && token.equals(tokenPedido)) {
            token = null;
            inicio = null;
            uid = null;
        }
    }

    private boolean expirou(LocalDateTime agora) {
        return inicio == null || !agora.isBefore(inicio.plusSeconds(SEGUNDOS));
    }
}
