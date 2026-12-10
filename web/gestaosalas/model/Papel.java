package com.uem.gestaosalas.model;

/**
 * Papel de um administrador.
 *  MASTER: gere os outros administradores e ve a auditoria (alem de tudo o que um ADMIN faz).
 *  ADMIN:  gere o sistema (docentes, salas, horarios, reservas...) e so edita os proprios dados.
 */
public enum Papel {
    MASTER("Master"),
    ADMIN("Administrador");

    private final String rotulo;

    Papel(String rotulo) {
        this.rotulo = rotulo;
    }

    public String getRotulo() {
        return rotulo;
    }
}
