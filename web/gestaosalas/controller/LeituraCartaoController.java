package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.Docente;
import com.uem.gestaosalas.repository.DocenteRepository;
import com.uem.gestaosalas.service.LeituraCartaoService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Usado pelo formulario de docente (administrador autenticado): abre o pedido
 * de leitura, consulta o estado a cada segundo e cancela.
 */
@RestController
@RequestMapping("/docentes/leitura")
public class LeituraCartaoController {

    private final LeituraCartaoService leitura;
    private final DocenteRepository docenteRepository;

    public LeituraCartaoController(LeituraCartaoService leitura, DocenteRepository docenteRepository) {
        this.leitura = leitura;
        this.docenteRepository = docenteRepository;
    }

    @PostMapping("/iniciar")
    public Map<String, Object> iniciar() {
        String token = leitura.iniciar(LocalDateTime.now());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("token", token);
        r.put("segundos", LeituraCartaoService.SEGUNDOS);
        return r;
    }

    @GetMapping("/estado")
    public Map<String, Object> estado(@RequestParam String token,
                                      @RequestParam(required = false) Integer docenteId) {
        LeituraCartaoService.Estado e = leitura.estado(token, LocalDateTime.now());
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("fase", e.fase().name());
        r.put("segundosRestantes", e.segundosRestantes());
        r.put("uid", e.uid());
        if (e.uid() != null) {
            Optional<Docente> dono = docenteRepository.findByUidRfid(e.uid());
            boolean deOutro = dono.isPresent() && !dono.get().getId().equals(docenteId);
            r.put("livre", !deOutro);
            r.put("donoNome", deOutro ? dono.get().getNome() : null);
        }
        return r;
    }

    @PostMapping("/cancelar")
    public void cancelar(@RequestParam String token) {
        leitura.cancelar(token);
    }
}
