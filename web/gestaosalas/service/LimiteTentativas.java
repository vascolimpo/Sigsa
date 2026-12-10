package com.uem.gestaosalas.service;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limite de tentativas de login falhadas, por endereco IP e por utilizador.
 * Depois de MAX_POR_IP (ou MAX_POR_UTILIZADOR) falhas dentro da janela, o IP (ou o
 * utilizador) fica bloqueado ate a falha mais antiga sair da janela. Um login com
 * sucesso apaga as falhas desse IP e desse utilizador. Fica em memoria: reiniciar o
 * servidor zera tudo, o que chega para este sistema.
 */
@Component
public class LimiteTentativas {

    public static final int MAX_POR_IP = 5;
    public static final int MAX_POR_UTILIZADOR = 10;
    public static final Duration JANELA = Duration.ofMinutes(10);

    private final ConcurrentHashMap<String, Deque<LocalDateTime>> falhas = new ConcurrentHashMap<>();

    /** Minutos que faltam para poder tentar de novo (0 se nao esta bloqueado). */
    public long minutosDeBloqueio(String ip, String utilizador, LocalDateTime agora) {
        long a = segundosRestantes(chaveIp(ip), MAX_POR_IP, agora);
        long b = segundosRestantes(chaveUtilizador(utilizador), MAX_POR_UTILIZADOR, agora);
        long segundos = Math.max(a, b);
        return segundos <= 0 ? 0 : Math.max(1, (segundos + 59) / 60);
    }

    public boolean bloqueado(String ip, String utilizador, LocalDateTime agora) {
        return minutosDeBloqueio(ip, utilizador, agora) > 0;
    }

    public void registarFalha(String ip, String utilizador, LocalDateTime agora) {
        regista(chaveIp(ip), agora);
        regista(chaveUtilizador(utilizador), agora);
        if (falhas.size() > 10_000) {
            falhas.keySet().removeIf(k -> segundosRestantes(k, 1, agora) <= 0 && vazia(k, agora));
        }
    }

    public void registarSucesso(String ip, String utilizador) {
        falhas.remove(chaveIp(ip));
        falhas.remove(chaveUtilizador(utilizador));
    }

    // ------------------------------------------------------------

    private void regista(String chave, LocalDateTime agora) {
        if (chave == null) {
            return;
        }
        Deque<LocalDateTime> fila = falhas.computeIfAbsent(chave, k -> new ArrayDeque<>());
        synchronized (fila) {
            limpar(fila, agora);
            fila.addLast(agora);
        }
    }

    private long segundosRestantes(String chave, int maximo, LocalDateTime agora) {
        if (chave == null) {
            return 0;
        }
        Deque<LocalDateTime> fila = falhas.get(chave);
        if (fila == null) {
            return 0;
        }
        synchronized (fila) {
            limpar(fila, agora);
            if (fila.size() < maximo) {
                return 0;
            }
            // so deixa de estar bloqueado quando as falhas em excesso saem da janela
            LocalDateTime[] t = fila.toArray(new LocalDateTime[0]);
            LocalDateTime decisiva = t[t.length - maximo];
            return Math.max(0, Duration.between(agora, decisiva.plus(JANELA)).getSeconds());
        }
    }

    private boolean vazia(String chave, LocalDateTime agora) {
        Deque<LocalDateTime> fila = falhas.get(chave);
        if (fila == null) {
            return true;
        }
        synchronized (fila) {
            limpar(fila, agora);
            return fila.isEmpty();
        }
    }

    private void limpar(Deque<LocalDateTime> fila, LocalDateTime agora) {
        LocalDateTime limite = agora.minus(JANELA);
        while (!fila.isEmpty() && !fila.peekFirst().isAfter(limite)) {
            fila.removeFirst();
        }
    }

    private static String chaveIp(String ip) {
        return ip == null || ip.isBlank() ? null : "ip:" + ip.trim();
    }

    private static String chaveUtilizador(String utilizador) {
        return utilizador == null || utilizador.isBlank() ? null : "u:" + utilizador.trim().toLowerCase(Locale.ROOT);
    }
}
