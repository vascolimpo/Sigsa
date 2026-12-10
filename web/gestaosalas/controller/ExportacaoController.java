package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.service.AuditoriaService;
import com.uem.gestaosalas.util.ExcelSimples;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Exportar para Excel o que esta no ecra. O navegador envia as linhas que passam no filtro
 * (assim o ficheiro e igual ao que o utilizador ve) e o servidor so as formata num .xlsx.
 * Cada exportacao fica na auditoria.
 */
@RestController
@RequestMapping("/exportar")
public class ExportacaoController {

    private static final int MAX_LINHAS = 20000;
    private static final int MAX_COLUNAS = 40;
    private static final int MAX_TEXTO = 2000;

    public record PedidoExportacao(String titulo, String filtro, List<String> cabecalhos, List<List<String>> linhas) { }

    public record PedidoImpressao(String titulo, Integer linhas) { }

    private final AuditoriaService auditoria;

    public ExportacaoController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @PostMapping("/excel")
    public ResponseEntity<byte[]> excel(@RequestBody PedidoExportacao pedido, Principal principal,
                                        HttpServletRequest request) throws IOException {
        if (pedido == null || pedido.cabecalhos() == null || pedido.linhas() == null
                || pedido.cabecalhos().isEmpty() || pedido.cabecalhos().size() > MAX_COLUNAS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pedido de exportação inválido.");
        }
        if (pedido.linhas().size() > MAX_LINHAS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Demasiadas linhas (máximo " + MAX_LINHAS + "). Use os filtros para reduzir.");
        }

        String titulo = cortar(pedido.titulo() == null || pedido.titulo().isBlank() ? "Dados" : pedido.titulo().trim(), 80);
        List<String> cabecalhos = new ArrayList<>();
        for (String c : pedido.cabecalhos()) {
            cabecalhos.add(cortar(c == null ? "" : c, 100));
        }
        List<List<String>> linhas = new ArrayList<>();
        for (List<String> l : pedido.linhas()) {
            List<String> nova = new ArrayList<>();
            if (l != null) {
                for (String v : l) {
                    nova.add(cortar(v == null ? "" : v, MAX_TEXTO));
                }
            }
            linhas.add(nova);
        }

        String utilizador = principal != null ? principal.getName() : "?";
        String filtro = pedido.filtro() == null || pedido.filtro().isBlank() ? "sem filtros" : "filtro: " + cortar(pedido.filtro().trim(), 200);
        String info = "Gerado em " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))
                + " por " + utilizador + " · " + linhas.size() + (linhas.size() == 1 ? " linha" : " linhas") + " · " + filtro;

        byte[] ficheiro = ExcelSimples.gerar(titulo, titulo, info, cabecalhos, linhas);
        String nome = nomeSeguro(titulo) + "-" + LocalDate.now() + ".xlsx";

        auditoria.registar("EXPORTAR", utilizador, request.getRemoteAddr(),
                "Exportou «" + titulo + "» para Excel (" + linhas.size() + (linhas.size() == 1 ? " linha" : " linhas")
                        + ", " + filtro + ")", "OK");

        return ResponseEntity.ok()
                // Nome so com letras, numeros, "-" e "_": cabe num filename simples, sem codificacao especial
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nome + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(ficheiro);
    }

    /** O PDF faz-se no navegador (Imprimir > Guardar como PDF); aqui so se regista que aconteceu. */
    @PostMapping("/impressao")
    public void impressao(@RequestBody PedidoImpressao pedido, Principal principal, HttpServletRequest request) {
        String titulo = pedido == null || pedido.titulo() == null ? "Dados" : cortar(pedido.titulo().trim(), 80);
        int n = pedido == null || pedido.linhas() == null ? 0 : pedido.linhas();
        auditoria.registar("IMPRIMIR", principal != null ? principal.getName() : null, request.getRemoteAddr(),
                "Imprimiu / guardou em PDF «" + titulo + "» (" + n + (n == 1 ? " linha" : " linhas") + ")", "OK");
    }

    private static String cortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** "Histórico – Reservas" -> "historico-reservas" */
    static String nomeSeguro(String titulo) {
        String s = Normalizer.normalize(titulo, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        s = s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return s.isEmpty() ? "dados" : s;
    }
}
