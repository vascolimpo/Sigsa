package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.service.ChaveDispositivo;
import com.uem.gestaosalas.service.LeituraCartaoService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Rota do leitor de cartoes do gabinete do administrador (ESP32 + RC522).
 * Nao mexe no estado das salas: so entrega o UID ao pedido de leitura aberto
 * no formulario de docente. Protegida pela chave de dispositivo.
 */
@RestController
@RequestMapping("/api/esp32/registo")
public class RegistoCartaoController {

    public record PedidoRegisto(String uid) { }

    private final LeituraCartaoService leitura;
    private final ChaveDispositivo chave;

    public RegistoCartaoController(LeituraCartaoService leitura, ChaveDispositivo chave) {
        this.leitura = leitura;
        this.chave = chave;
    }

    @PostMapping
    public Map<String, String> registar(@RequestHeader(value = "X-Chave-Dispositivo", required = false) String chaveEnviada,
                                        @RequestBody PedidoRegisto pedido) {
        chave.validar(chaveEnviada);
        LeituraCartaoService.Resultado r = leitura.registarLeitura(pedido.uid(), LocalDateTime.now());
        return Map.of("resultado", r.name());
    }
}
