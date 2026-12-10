package com.uem.gestaosalas.service;

import java.util.List;

/** O que aconteceu ao cancelar uma reserva e tentar devolver as aulas deslocadas. */
public record ResultadoCancelamento(int devolvidas, List<String> naoDevolvidas) {
    public int getDevolvidas() { return devolvidas; }
    public List<String> getNaoDevolvidas() { return naoDevolvidas; }
}
