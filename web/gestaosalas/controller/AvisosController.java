package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.AvisoInicioDTO;
import com.uem.gestaosalas.service.AtencaoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Alimenta o sino do topo: as mesmas situacoes que antes apareciam em "Requer atencao" no inicio.
 * E so leitura e e pedido a cada minuto, por isso nao entra na auditoria.
 */
@RestController
public class AvisosController {

    private final AtencaoService atencaoService;

    public AvisosController(AtencaoService atencaoService) {
        this.atencaoService = atencaoService;
    }

    @GetMapping("/avisos")
    public List<AvisoInicioDTO> avisos() {
        return atencaoService.avisos(LocalDateTime.now());
    }
}
