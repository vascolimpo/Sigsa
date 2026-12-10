package com.uem.gestaosalas.util;

import java.time.LocalDateTime;

/**
 * Decide o que fazer com um codigo de recuperacao: aceitar, recusar ou invalidar.
 * Sem dependencias do Spring, para poder ser testada isoladamente.
 */
public final class RegrasCodigo {

    public enum Estado {
        /** Codigo certo, dentro do prazo e das tentativas: aceitar. */
        OK,
        /** Codigo errado, mas ainda ha tentativas. */
        ERRADO,
        /** Codigo errado e foi a ultima tentativa: invalidar. */
        ESGOTADO,
        /** Fora do prazo: invalidar. */
        EXPIRADO,
        /** Ja usado ou invalidado antes. */
        INVALIDO
    }

    private RegrasCodigo() {
    }

    /**
     * @param tentativasFeitas tentativas erradas ate agora (antes desta)
     * @param maxTentativas    tentativas erradas permitidas por codigo
     */
    public static Estado avaliar(LocalDateTime agora, LocalDateTime expiraEm, LocalDateTime usadoEm,
                                 int tentativasFeitas, int maxTentativas, boolean codigoCerto) {
        if (usadoEm != null) {
            return Estado.INVALIDO;
        }
        if (agora.isAfter(expiraEm)) {
            return Estado.EXPIRADO;
        }
        if (tentativasFeitas >= maxTentativas) {
            return Estado.ESGOTADO;
        }
        if (codigoCerto) {
            return Estado.OK;
        }
        return tentativasFeitas + 1 >= maxTentativas ? Estado.ESGOTADO : Estado.ERRADO;
    }
}
