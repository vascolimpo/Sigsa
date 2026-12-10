package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.ReservaPublicaDTO;
import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Reserva;
import com.uem.gestaosalas.model.Sala;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Rota publica (como /api/painel/estados) que alimenta a pagina "Salas reservadas".
 * So le dados; mostra reservas activas e deslocamentos activos de hoje em diante.
 */
@RestController
@RequestMapping("/api/painel/reservas")
public class ReservasPublicasController {

    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;

    public ReservasPublicasController(ReservaRepository reservaRepository,
                                      DeslocamentoRepository deslocamentoRepository) {
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<ReservaPublicaDTO> listar() {
        LocalDateTime agora = LocalDateTime.now();
        LocalDate hoje = agora.toLocalDate();
        LocalTime horaAgora = agora.toLocalTime();
        List<ReservaPublicaDTO> saida = new ArrayList<>();

        for (Reserva r : reservaRepository.findByDataGreaterThanEqualOrderByDataAscHoraInicioAsc(hoje)) {
            if (r.getEstado() != EstadoReserva.ATIVA || jaTerminou(r.getData(), r.getHoraFim(), hoje, horaAgora)) {
                continue;
            }
            saida.add(new ReservaPublicaDTO("RESERVA", r.getData(), r.getHoraInicio(), r.getHoraFim(),
                    r.getSala().getIdentificador(), sigla(r.getSala()), r.getTitulo(),
                    r.getDisciplina() != null ? r.getDisciplina().getNome() : null,
                    null, null, null, null));
        }

        for (Deslocamento d : deslocamentoRepository.findByDataGreaterThanEqualAndEstado(hoje, EstadoDeslocamento.ATIVO)) {
            Horario h = d.getHorario();
            if (jaTerminou(d.getData(), h.getHoraFim(), hoje, horaAgora)) {
                continue;
            }
            saida.add(new ReservaPublicaDTO("DESLOCAMENTO", d.getData(), h.getHoraInicio(), h.getHoraFim(),
                    d.getSalaDestino().getIdentificador(), sigla(d.getSalaDestino()), null,
                    h.getDisciplina().getNome(), h.getSiglasCursos(), h.getNivel(),
                    h.getSala().getIdentificador(), d.getMotivo()));
        }

        saida.sort(Comparator.comparing(ReservaPublicaDTO::data)
                .thenComparing(ReservaPublicaDTO::horaInicio)
                .thenComparing(ReservaPublicaDTO::sala));
        return saida;
    }

    private static boolean jaTerminou(LocalDate data, LocalTime fim, LocalDate hoje, LocalTime horaAgora) {
        return data.equals(hoje) && !fim.isAfter(horaAgora);
    }

    private static String sigla(Sala sala) {
        return sala.getDepartamento() != null ? sala.getDepartamento().getSigla() : null;
    }
}
