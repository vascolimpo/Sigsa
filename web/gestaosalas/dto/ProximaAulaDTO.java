package com.uem.gestaosalas.dto;

/**
 * A ocupacao seguinte numa sala (aula ou reserva). "hoje" e true se
 * ainda for hoje; caso contrario "diaSemana" diz em que dia
 * (SEGUNDA ... SABADO, DOMINGO) esta a proxima.
 *
 * "tipo" e AULA ou RESERVA. Numa reserva, "disciplina" traz a
 * ocasiao (texto livre) e "curso"/"nivel" vem vazios.
 * "deslocadaDe" so vem preenchido numa aula deslocada para esta sala.
 */
public record ProximaAulaDTO(
        boolean hoje,
        String diaSemana,
        String disciplina,
        String docente,
        String curso,
        Integer nivel,
        String horaInicio,
        String horaFim,
        String tipo,
        String data,
        String deslocadaDe
) {
}
