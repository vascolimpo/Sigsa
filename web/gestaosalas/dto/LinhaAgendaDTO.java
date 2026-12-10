package com.uem.gestaosalas.dto;

import java.time.LocalTime;

/**
 * Uma linha da "agenda de hoje" no inicio: aula (fixa, ou deslocada
 * para outra sala) ou reserva. "etiqueta" so vem preenchida em
 * reservas ("Reserva") e em aulas deslocadas ("Deslocada de X").
 */
public record LinhaAgendaDTO(LocalTime inicio, String hora, String sala, String titulo, String detalhe, String etiqueta, String fase) {

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public LocalTime getInicio() { return inicio; }
    public String getHora() { return hora; }
    public String getSala() { return sala; }
    public String getTitulo() { return titulo; }
    public String getDetalhe() { return detalhe; }
    public String getEtiqueta() { return etiqueta; }
    /** "passada", "agora" ou "depois", para realcar a linha. */
    public String getFase() { return fase; }
}
