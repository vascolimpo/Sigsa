package com.uem.gestaosalas.util;

/**
 * Normaliza o UID de um cartao RFID para um formato unico:
 * sem espacos, ":" ou "-", e em maiusculas. Devolve null se o
 * resultado ficar vazio, para que "sem cartao" seja sempre null
 * (e nunca "") na base de dados e nos pedidos do ESP32.
 */
public final class UidRfid {

    private UidRfid() {
    }

    public static String normalizar(String uid) {
        if (uid == null) {
            return null;
        }
        String limpo = uid.replaceAll("[\\s:\\-]", "").toUpperCase();
        return limpo.isEmpty() ? null : limpo;
    }
}
