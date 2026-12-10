package com.uem.gestaosalas.service;

import com.uem.gestaosalas.model.DiaSemana;
import com.uem.gestaosalas.model.Deslocamento;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.Horario;
import com.uem.gestaosalas.model.Sala;
import com.uem.gestaosalas.model.Turno;
import com.uem.gestaosalas.repository.DeslocamentoRepository;
import com.uem.gestaosalas.repository.HorarioRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Monta a grelha semanal: por sala (o que ocupa a sala, com reservas e deslocamentos)
 * ou por turma (curso + nivel + turno: onde tem aula cada dia).
 */
@Service
public class GrelhaHorarioService {

    private static final String[] NOMES = {"Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado"};
    private static final DateTimeFormatter DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final SalaEstadoService salaEstadoService;
    private final HorarioRepository horarioRepository;
    private final DeslocamentoRepository deslocamentoRepository;

    public GrelhaHorarioService(SalaEstadoService salaEstadoService,
                                HorarioRepository horarioRepository,
                                DeslocamentoRepository deslocamentoRepository) {
        this.salaEstadoService = salaEstadoService;
        this.horarioRepository = horarioRepository;
        this.deslocamentoRepository = deslocamentoRepository;
    }

    /** Segunda-feira da semana a que a data pertence. */
    public static LocalDate segundaDe(LocalDate data) {
        return data.minusDays(data.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue());
    }

    // ---------------------------------------------------------------- por sala

    public GrelhaHorario porSala(Sala sala, LocalDate segunda, LocalDateTime agora) {
        List<GrelhaHorario.Dia> dias = criarDias(segunda, agora.toLocalDate());
        for (GrelhaHorario.Dia dia : dias) {
            // o que ocupa a sala nesse dia (aulas, aulas deslocadas para ca, reservas)
            for (Ocupacao o : salaEstadoService.ocupacoes(sala.getId(), dia.getData())) {
                if (o.ehAula()) {
                    String detalhe = o.horario().getSiglasCursos() + " " + o.horario().getNivel() + "º"
                            + (o.deslocadaDe() != null ? " · deslocada de " + o.deslocadaDe() : "");
                    dia.getBlocos().add(new GrelhaHorario.Bloco(
                            o.deslocadaDe() != null ? "deslocada-dentro" : "aula",
                            minutos(o.inicio()), minutos(o.fim()), o.titulo(), detalhe));
                } else {
                    String detalhe = o.reserva().getDisciplina() != null ? "Reserva · com cartão" : "Reserva";
                    dia.getBlocos().add(new GrelhaHorario.Bloco("reserva",
                            minutos(o.inicio()), minutos(o.fim()), o.titulo(), detalhe));
                }
            }
            // aulas desta sala que nesse dia foram para outra sala
            DiaSemana ds = diaSemana(dia.getData());
            for (Horario h : horarioRepository.findBySalaIdAndDiaSemana(sala.getId(), ds)) {
                for (Deslocamento d : deslocamentoRepository.findByHorarioIdAndDataAndEstado(
                        h.getId(), dia.getData(), EstadoDeslocamento.ATIVO)) {
                    dia.getBlocos().add(new GrelhaHorario.Bloco("deslocada-fora",
                            minutos(h.getHoraInicio()), minutos(h.getHoraFim()),
                            h.getDisciplina().getNome(),
                            "Deslocada para " + d.getSalaDestino().getIdentificador()));
                }
            }
        }
        return fechar(dias, agora);
    }

    // ---------------------------------------------------------------- por turma

    public GrelhaHorario porTurma(Integer cursoId, Integer nivel, Turno turno, LocalDate segunda, LocalDateTime agora) {
        List<GrelhaHorario.Dia> dias = criarDias(segunda, agora.toLocalDate());
        List<Horario> aulas = new ArrayList<>();
        for (Horario h : horarioRepository.findAll()) {
            if (h.temCurso(cursoId) && h.getNivel().equals(nivel)
                    && (turno == null || h.getTurno() == turno)) {
                aulas.add(h);
            }
        }
        for (GrelhaHorario.Dia dia : dias) {
            DiaSemana ds = diaSemana(dia.getData());
            for (Horario h : aulas) {
                if (h.getDiaSemana() != ds) {
                    continue;
                }
                List<Deslocamento> desl = deslocamentoRepository.findByHorarioIdAndDataAndEstado(
                        h.getId(), dia.getData(), EstadoDeslocamento.ATIVO);
                String sala = h.getSala().getIdentificador();
                String tipo = "aula";
                String detalhe;
                if (!desl.isEmpty()) {
                    tipo = "deslocada-dentro";
                    detalhe = "Sala " + desl.get(0).getSalaDestino().getIdentificador() + " (deslocada de " + sala + ")";
                } else {
                    detalhe = "Sala " + sala;
                }
                if (h.getDocente() != null) {
                    detalhe += " · " + h.getDocente().getNome();
                }
                dia.getBlocos().add(new GrelhaHorario.Bloco(tipo,
                        minutos(h.getHoraInicio()), minutos(h.getHoraFim()), h.getDisciplina().getNome(), detalhe));
            }
        }
        return fechar(dias, agora);
    }

    // ---------------------------------------------------------------- comum

    private List<GrelhaHorario.Dia> criarDias(LocalDate segunda, LocalDate hoje) {
        List<GrelhaHorario.Dia> dias = new ArrayList<>();
        for (int i = 0; i < NOMES.length; i++) {
            LocalDate d = segunda.plusDays(i);
            dias.add(new GrelhaHorario.Dia(d, NOMES[i], d.format(DIA_MES), d.equals(hoje)));
        }
        return dias;
    }

    private GrelhaHorario fechar(List<GrelhaHorario.Dia> dias, LocalDateTime agora) {
        int menor = 7 * 60, maior = 19 * 60;
        for (GrelhaHorario.Dia d : dias) {
            for (GrelhaHorario.Bloco b : d.getBlocos()) {
                menor = Math.min(menor, b.getInicioMin());
                maior = Math.max(maior, b.getFimMin());
            }
        }
        int horaInicio = menor / 60;
        int horaFim = Math.min(24, (maior + 59) / 60);
        for (GrelhaHorario.Dia d : dias) {
            d.getBlocos().sort(Comparator.comparingInt(GrelhaHorario.Bloco::getInicioMin));
            for (GrelhaHorario.Bloco b : d.getBlocos()) {
                int topo = (b.getInicioMin() - horaInicio * 60) * GrelhaHorario.PX_POR_HORA / 60;
                int altura = Math.max(22, (b.getFimMin() - b.getInicioMin()) * GrelhaHorario.PX_POR_HORA / 60);
                b.posicionar(topo, altura);
            }
            distribuir(d.getBlocos());
            if (d.isHoje()) {
                int m = agora.getHour() * 60 + agora.getMinute();
                if (m >= horaInicio * 60 && m <= horaFim * 60) {
                    d.setAgoraTopo((m - horaInicio * 60) * GrelhaHorario.PX_POR_HORA / 60);
                }
            }
        }
        return new GrelhaHorario(dias, horaInicio, horaFim);
    }

    /** Blocos que se sobrepoem dividem a largura da coluna em faixas lado a lado. */
    static void distribuir(List<GrelhaHorario.Bloco> blocos) {
        int i = 0;
        while (i < blocos.size()) {
            // grupo = blocos encadeados por sobreposicao
            int fimGrupo = blocos.get(i).getFimMin();
            int j = i + 1;
            while (j < blocos.size() && blocos.get(j).getInicioMin() < fimGrupo) {
                fimGrupo = Math.max(fimGrupo, blocos.get(j).getFimMin());
                j++;
            }
            List<Integer> fimPorFaixa = new ArrayList<>();
            int[] faixaDe = new int[j - i];
            for (int k = i; k < j; k++) {
                GrelhaHorario.Bloco b = blocos.get(k);
                int faixa = -1;
                for (int f = 0; f < fimPorFaixa.size(); f++) {
                    if (fimPorFaixa.get(f) <= b.getInicioMin()) {
                        faixa = f;
                        break;
                    }
                }
                if (faixa == -1) {
                    fimPorFaixa.add(b.getFimMin());
                    faixa = fimPorFaixa.size() - 1;
                } else {
                    fimPorFaixa.set(faixa, b.getFimMin());
                }
                faixaDe[k - i] = faixa;
            }
            int n = fimPorFaixa.size();
            for (int k = i; k < j; k++) {
                blocos.get(k).faixa(faixaDe[k - i] * 100 / n, 100 / n);
            }
            i = j;
        }
    }

    private static int minutos(LocalTime t) {
        return t.getHour() * 60 + t.getMinute();
    }

    private static DiaSemana diaSemana(LocalDate d) {
        return switch (d.getDayOfWeek()) {
            case MONDAY -> DiaSemana.SEGUNDA;
            case TUESDAY -> DiaSemana.TERCA;
            case WEDNESDAY -> DiaSemana.QUARTA;
            case THURSDAY -> DiaSemana.QUINTA;
            case FRIDAY -> DiaSemana.SEXTA;
            case SATURDAY -> DiaSemana.SABADO;
            default -> null;
        };
    }
}
