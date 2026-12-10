package com.uem.gestaosalas.dto;

/**
 * Aviso mostrado na sala ORIGINAL: "a aula X, as HH:mm, foi deslocada
 * para a sala Y". Serve para quem chega a porta saber onde ir.
 */
public record AvisoDeslocamentoDTO(
        String disciplina,
        String curso,
        Integer nivel,
        String horaInicio,
        String horaFim,
        String salaDestino,
        String motivo
) {
}
