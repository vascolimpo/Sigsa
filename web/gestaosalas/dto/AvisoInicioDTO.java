package com.uem.gestaosalas.dto;

/**
 * Uma linha de "Requer atencao" no inicio. nivel: "alerta", "aviso" ou "info".
 * ligacao/ligacaoTexto levam ao sitio onde se resolve (podem ser null).
 */
public record AvisoInicioDTO(String nivel, String titulo, String texto, String ligacao, String ligacaoTexto) {

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public String getNivel() { return nivel; }
    public String getTitulo() { return titulo; }
    public String getTexto() { return texto; }
    public String getLigacao() { return ligacao; }
    public String getLigacaoTexto() { return ligacaoTexto; }
}
