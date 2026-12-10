package com.uem.gestaosalas.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * O que a pagina publica "Salas reservadas" mostra. Deliberadamente sem nomes de docentes
 * nem do administrador que registou a marcacao: so quando, onde e para que.
 *
 * tipo: "RESERVA" (sala ocupada para uma ocasiao) ou "DESLOCAMENTO" (aula que mudou de sala).
 * Numa reserva, "titulo" e a ocasiao e "disciplina" pode vir vazia; num deslocamento,
 * "sala" e a sala de destino e "salaOrigem" a sala do horario.
 */
public record ReservaPublicaDTO(
        String tipo,
        LocalDate data,
        LocalTime horaInicio,
        LocalTime horaFim,
        String sala,
        String departamentoSigla,
        String titulo,
        String disciplina,
        String curso,
        Integer nivel,
        String salaOrigem,
        String motivo
) {
}
