package com.uem.gestaosalas.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Chave partilhada entre o servidor e os dispositivos (cabecalho X-Chave-Dispositivo).
 * Configurada em application.properties: dispositivos.chave=...
 * Sem chave configurada, as rotas protegidas por ela recusam tudo.
 */
@Component
public class ChaveDispositivo {

    private final String chave;

    public ChaveDispositivo(@Value("${dispositivos.chave:}") String chave) {
        this.chave = chave == null ? "" : chave.trim();
    }

    public void validar(String enviada) {
        if (chave.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Chave de dispositivo não configurada (dispositivos.chave em application.properties).");
        }
        byte[] a = chave.getBytes(StandardCharsets.UTF_8);
        byte[] b = (enviada == null ? "" : enviada.trim()).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(a, b)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Chave de dispositivo inválida.");
        }
    }
}
