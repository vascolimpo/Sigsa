package com.uem.gestaosalas.dto;

import com.uem.gestaosalas.model.Deslocamento;

/** Um deslocamento com o estado ja traduzido para a pagina. */
public record LinhaDeslocamentoDTO(Deslocamento deslocamento, String estadoTexto, String selo, boolean anulavel) {

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public Deslocamento getDeslocamento() { return deslocamento; }
    public String getEstadoTexto() { return estadoTexto; }
    public String getSelo() { return selo; }
    public boolean isAnulavel() { return anulavel; }
}
