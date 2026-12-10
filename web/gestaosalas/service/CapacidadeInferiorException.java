package com.uem.gestaosalas.service;

import java.util.List;

/**
 * A sala escolhida para uma aula tem menos lugares do que a atual.
 * Nao e proibido (a turma pode ser pequena): a pagina avisa e o
 * administrador decide se desloca mesmo assim ou escolhe outra sala.
 * "aulas" e o plano de deslocamento (so nas reservas), para a pagina o voltar a mostrar.
 */
public class CapacidadeInferiorException extends RegraNegocioException {

    private final List<AvisoCapacidade> avisos;
    private final List<AulaAfectada> aulas;

    public CapacidadeInferiorException(String mensagem, List<AvisoCapacidade> avisos, List<AulaAfectada> aulas) {
        super(mensagem);
        this.avisos = avisos;
        this.aulas = aulas;
    }

    public List<AvisoCapacidade> getAvisos() { return avisos; }
    public List<AulaAfectada> getAulas() { return aulas; }
}
