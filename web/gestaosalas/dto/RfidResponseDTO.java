package com.uem.gestaosalas.dto;

/**
 * "tipo" pode ser "INICIO" (aula começou), "FIM" (aula terminou) ou
 * "HEARTBEAT" (confirmação do heartbeat). Quando "sucesso" é falso,
 * "erro" contém o motivo (ex: "cartao_nao_reconhecido",
 * "docente_nao_pertence_a_aula", "sala_ja_em_uso", "docente_inativo").
 */
public record RfidResponseDTO(
        boolean sucesso,
        String tipo,
        String erro,
        String disciplina,
        String docente,
        String curso,
        Integer nivel,
        String horaInicio,
        String horaFim
) {
}