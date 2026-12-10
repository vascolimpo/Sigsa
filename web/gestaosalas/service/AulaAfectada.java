package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Sala;

import java.util.List;

/**
 * Uma aula que tem de mudar de sala para a reserva poder ser feita:
 * as salas livres no horario da aula e a que o sistema sugere.
 */
public record AulaAfectada(Horario horario, List<Sala> livres, Sala sugerida) {

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public Horario getHorario() { return horario; }
    public List<Sala> getLivres() { return livres; }
    public Sala getSugerida() { return sugerida; }
}
