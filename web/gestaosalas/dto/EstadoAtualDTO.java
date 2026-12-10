package com.uem.gestaosalas.dto;

import java.util.List;

/**
 * Estado actual de uma sala, consumido pelo ESP32.
 *
 * "disciplina" e o nome da disciplina (aula) ou a ocasiao (reserva);
 * "tipo" diz qual dos dois e (AULA / RESERVA). "minutosRestantes" so
 * vem preenchido quando ha algo previsto agora. "deslocadaDe" e a sala
 * original, se esta aula foi deslocada para ca. "avisos" lista as aulas
 * desta sala que foram deslocadas para outra sala (hoje, ainda por
 * terminar). "proxima" e a ocupacao seguinte (ou null).
 */
public record EstadoAtualDTO(
        String estado,
        String tipo,
        String disciplina,
        String docente,
        String curso,
        Integer nivel,
        String horaInicio,
        String horaFim,
        Integer minutosRestantes,
        String deslocadaDe,
        List<AvisoDeslocamentoDTO> avisos,
        ProximaAulaDTO proxima
) {
}
