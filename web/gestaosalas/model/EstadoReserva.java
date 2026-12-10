package com.uem.gestaosalas.model;

/**
 * ATIVA     - a reserva conta para a ocupacao da sala (ainda por
 *             acontecer, a decorrer ou ja realizada).
 * CANCELADA - cancelada por um administrador; deixa de ocupar a sala.
 * NAO_USADA - reserva com disciplina em que ninguem passou o cartao
 *             dentro da tolerancia; a sala foi libertada.
 */
public enum EstadoReserva {
    ATIVA, CANCELADA, NAO_USADA
}
