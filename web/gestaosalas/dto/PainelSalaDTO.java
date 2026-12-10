package com.uem.gestaosalas.dto;

import java.time.LocalTime;
import java.util.List;

/**
 * O que o painel de estado precisa de saber sobre uma sala, num
 * formato simples e ja "achatado" (sem relacoes JPA por tras) para
 * ser convertido directamente em JSON.
 *
 * "tipo": AULA ou RESERVA. Numa reserva, "disciplinaNome" traz a
 * ocasiao. "deslocadaDe": sala original, se a aula foi deslocada para
 * esta sala. "avisos": aulas desta sala deslocadas para outra sala.
 */
public record PainelSalaDTO(
        Integer salaId,
        String identificador,
        String estado,               // "LIVRE", "AGENDADA" ou "EM_CURSO"
        String tipo,                 // "AULA", "RESERVA" ou null
        String disciplinaNome,       // null se a sala estiver livre
        String docenteNome,
        String cursoSigla,
        Integer nivel,
        String diaSemana,
        LocalTime horaInicio,
        LocalTime horaFim,
        boolean dispositivoOnline,
        Integer minutosRestantes,    // null se a sala estiver livre
        String deslocadaDe,
        List<AvisoDeslocamentoDTO> avisos,
        ProximaAulaDTO proxima,      // null se nao houver ocupacao seguinte
        String departamentoSigla,    // null se a sala nao tiver departamento
        String departamentoNome
) {
}
