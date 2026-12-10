package com.uem.gestaosalas.dto;

import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.Reserva;

import java.util.List;

/**
 * Uma reserva com o estado ja traduzido para a pagina (texto e classe do selo).
 * "devolviveis": aulas ainda deslocadas por causa desta reserva (podem voltar ao cancelar).
 */
public record LinhaReservaDTO(Reserva reserva, String estadoTexto, String selo, boolean cancelavel,
                              List<Deslocamento> devolviveis) {

    public LinhaReservaDTO(Reserva reserva, String estadoTexto, String selo, boolean cancelavel) {
        this(reserva, estadoTexto, selo, cancelavel, List.of());
    }

    public LinhaReservaDTO comDevolviveis(List<Deslocamento> devolviveis) {
        return new LinhaReservaDTO(reserva, estadoTexto, selo, cancelavel, devolviveis);
    }

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public Reserva getReserva() { return reserva; }
    public String getEstadoTexto() { return estadoTexto; }
    public String getSelo() { return selo; }
    public boolean isCancelavel() { return cancelavel; }
    public List<Deslocamento> getDevolviveis() { return devolviveis; }
}
