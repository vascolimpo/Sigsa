package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import com.uem.gestaosalas.repository.ReservaRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Confere um horario fixo (novo ou editado) com o resto do sistema, alem da regra
 * "mesma sala, mesmo dia, sem sobreposicao" que o controlador ja verifica:
 *  - bloqueios: a mesma turma (curso + nivel + turno) noutra aula a essa hora; reservas e aulas
 *    deslocadas, ja marcadas para esta sala, que caem nesse dia da semana e hora;
 *  - avisos: o mesmo docente com outra aula a essa hora (o administrador pode confirmar,
 *    porque o assistente pode ficar numa sala e o regente ir a outra).
 */
@Service
public class ValidacaoHorarioService {

    public record Resultado(List<String> bloqueios, List<String> avisosDocente) { }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_DATAS = 3;

    private final HorarioRepository horarioRepository;
    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;

    public ValidacaoHorarioService(HorarioRepository horarioRepository,
                                   ReservaRepository reservaRepository,
                                   DeslocamentoRepository deslocamentoRepository) {
        this.horarioRepository = horarioRepository;
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
    }

    public Resultado verificar(Horario h, LocalDate hoje) {
        List<String> bloqueios = new ArrayList<>();
        List<String> avisos = new ArrayList<>();

        List<Horario> outros = horarioRepository.findAll().stream()
                .filter(o -> h.getId() == null || !h.getId().equals(o.getId()))
                .filter(o -> o.getDiaSemana() == h.getDiaSemana())
                .filter(o -> sobrepoe(h.getHoraInicio(), h.getHoraFim(), o.getHoraInicio(), o.getHoraFim()))
                .toList();

        // Mesma turma noutra aula a essa hora
        for (Horario o : outros) {
            if (o.getNivel().equals(h.getNivel()) && o.getTurno() == h.getTurno()) {
                List<String> comuns = new ArrayList<>();
                for (Curso c : h.getCursosTodos()) {
                    if (o.temCurso(c.getId())) {
                        comuns.add(c.getSigla());
                    }
                }
                if (!comuns.isEmpty()) {
                    bloqueios.add("A turma " + String.join(" + ", comuns) + " " + h.getNivel() + "º ano ("
                            + (h.getTurno() == Turno.LABORAL ? "laboral" : "pós-laboral")
                            + ") já tem aula de " + o.getDisciplina().getNome() + " nesse horário (sala "
                            + o.getSala().getIdentificador() + ", " + intervalo(o) + ").");
                }
            }
        }

        // Mesmo docente noutra aula a essa hora: so aviso
        if (h.getDocente() != null) {
            for (Horario o : outros) {
                if (o.getDocente().getId().equals(h.getDocente().getId())) {
                    avisos.add(h.getDocente().getNome() + " já tem aula de " + o.getDisciplina().getNome()
                            + " na sala " + o.getSala().getIdentificador() + ", " + intervalo(o) + ".");
                }
            }
        }

        // Reservas e aulas deslocadas ja marcadas para esta sala
        if (h.getSala() != null) {
            List<String> choques = new ArrayList<>();
            for (Reserva r : reservaRepository.findBySalaIdAndDataGreaterThanEqualAndEstado(
                    h.getSala().getId(), hoje, EstadoReserva.ATIVA)) {
                if (diaDe(r.getData()) == h.getDiaSemana()
                        && sobrepoe(h.getHoraInicio(), h.getHoraFim(), r.getHoraInicio(), r.getHoraFim())) {
                    choques.add("a reserva «" + r.getTitulo() + "» em " + r.getData().format(DATA)
                            + " (" + r.getHoraInicio().format(HORA) + "–" + r.getHoraFim().format(HORA) + ")");
                }
            }
            for (Deslocamento d : deslocamentoRepository.findByDataGreaterThanEqualAndEstado(hoje, EstadoDeslocamento.ATIVO)) {
                Horario dh = d.getHorario();
                if (d.getSalaDestino().getId().equals(h.getSala().getId())
                        && (h.getId() == null || !h.getId().equals(dh.getId()))
                        && diaDe(d.getData()) == h.getDiaSemana()
                        && sobrepoe(h.getHoraInicio(), h.getHoraFim(), dh.getHoraInicio(), dh.getHoraFim())) {
                    choques.add("a aula de " + dh.getDisciplina().getNome() + " deslocada para esta sala em "
                            + d.getData().format(DATA) + " (" + intervalo(dh) + ")");
                }
            }
            if (!choques.isEmpty()) {
                List<String> mostrar = choques.size() > MAX_DATAS ? choques.subList(0, MAX_DATAS) : choques;
                String extra = choques.size() > MAX_DATAS ? " e mais " + (choques.size() - MAX_DATAS) : "";
                bloqueios.add("A sala " + h.getSala().getIdentificador() + " já tem, nesse dia da semana e hora: "
                        + String.join("; ", mostrar) + extra
                        + ". Cancele ou desloque primeiro, ou escolha outro horário.");
            }
        }

        // Mudar dia ou hora de uma aula que tem ocorrencias deslocadas deixaria essas datas
        // com a aula no dia errado (aula fantasma): primeiro cancelam-se os deslocamentos.
        if (h.getId() != null) {
            Horario antigo = horarioRepository.findById(h.getId()).orElse(null);
            if (antigo != null && (antigo.getDiaSemana() != h.getDiaSemana()
                    || !antigo.getHoraInicio().equals(h.getHoraInicio())
                    || !antigo.getHoraFim().equals(h.getHoraFim()))) {
                String datas = datasDeslocadas(h.getId(), hoje);
                if (datas != null) {
                    bloqueios.add("Esta aula tem deslocamentos por realizar (" + datas
                            + "). Cancele-os primeiro para poder mudar o dia ou a hora.");
                }
            }
        }
        return new Resultado(bloqueios, avisos);
    }

    /** Mensagem a mostrar ao remover um horario com deslocamentos por realizar; null se nao houver. */
    public String bloqueioRemocao(Integer horarioId, LocalDate hoje) {
        String datas = datasDeslocadas(horarioId, hoje);
        return datas == null ? null
                : "Este horário tem deslocamentos por realizar (" + datas
                + "). Cancele-os primeiro para poder removê-lo.";
    }

    private String datasDeslocadas(Integer horarioId, LocalDate hoje) {
        List<String> datas = new ArrayList<>();
        for (Deslocamento d : deslocamentoRepository.findByDataGreaterThanEqualAndEstado(hoje, EstadoDeslocamento.ATIVO)) {
            if (d.getHorario().getId().equals(horarioId)) {
                datas.add(d.getData().format(DATA));
            }
        }
        if (datas.isEmpty()) {
            return null;
        }
        List<String> mostrar = datas.size() > MAX_DATAS ? datas.subList(0, MAX_DATAS) : datas;
        return String.join(", ", mostrar) + (datas.size() > MAX_DATAS ? " e mais " + (datas.size() - MAX_DATAS) : "");
    }

    private static String intervalo(Horario o) {
        return o.getHoraInicio().format(HORA) + "–" + o.getHoraFim().format(HORA);
    }

    private static boolean sobrepoe(LocalTime i1, LocalTime f1, LocalTime i2, LocalTime f2) {
        return i1.isBefore(f2) && i2.isBefore(f1);
    }

    private static DiaSemana diaDe(LocalDate data) {
        DayOfWeek d = data.getDayOfWeek();
        return switch (d) {
            case MONDAY -> DiaSemana.SEGUNDA;
            case TUESDAY -> DiaSemana.TERCA;
            case WEDNESDAY -> DiaSemana.QUARTA;
            case THURSDAY -> DiaSemana.QUINTA;
            case FRIDAY -> DiaSemana.SEXTA;
            case SATURDAY -> DiaSemana.SABADO;
            case SUNDAY -> null;
        };
    }
}
