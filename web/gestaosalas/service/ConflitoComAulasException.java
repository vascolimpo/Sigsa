package com.uem.gestaosalas.service;

import java.util.List;

/**
 * A reserva so e possivel se as aulas fixas que ocupam a sala nesse
 * intervalo mudarem de sala. Nao e um erro final: a pagina mostra
 * as aulas e pergunta para onde as deslocar.
 */
public class ConflitoComAulasException extends RegraNegocioException {

    private final List<AulaAfectada> aulas;

    public ConflitoComAulasException(String mensagem, List<AulaAfectada> aulas) {
        super(mensagem);
        this.aulas = aulas;
    }

    public List<AulaAfectada> getAulas() {
        return aulas;
    }
}
