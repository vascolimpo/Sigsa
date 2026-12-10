package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.Disciplina;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Reserva;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Uma ocupacao concreta de uma sala numa data: ou uma aula (fixa, ou
 * fixa deslocada para esta sala so nesse dia) ou uma reserva.
 * E o que o painel, o ESP32 e as verificacoes de conflito usam, para
 * tratarem aulas e reservas da mesma maneira.
 *
 * "deslocadaDe" so e preenchido numa aula que veio de outra sala:
 * e o identificador da sala original.
 */
public record Ocupacao(LocalDate data,
                       LocalTime inicio,
                       LocalTime fim,
                       Horario horario,
                       Reserva reserva,
                       String deslocadaDe) {

    public static Ocupacao aula(Horario h, LocalDate data, String deslocadaDe) {
        return new Ocupacao(data, h.getHoraInicio(), h.getHoraFim(), h, null, deslocadaDe);
    }

    public static Ocupacao reserva(Reserva r) {
        return new Ocupacao(r.getData(), r.getHoraInicio(), r.getHoraFim(), null, r, null);
    }

    public boolean ehAula() {
        return horario != null;
    }

    /** Disciplina associada (aula ou reserva com disciplina); null noutros casos. */
    public Disciplina disciplina() {
        if (horario != null) {
            return horario.getDisciplina();
        }
        return reserva != null ? reserva.getDisciplina() : null;
    }

    /** Texto principal: nome da disciplina (aula) ou a ocasiao (reserva). */
    public String titulo() {
        if (horario != null) {
            return horario.getDisciplina().getNome();
        }
        return reserva.getTitulo();
    }

    public String tipo() {
        return horario != null ? "AULA" : "RESERVA";
    }
}
