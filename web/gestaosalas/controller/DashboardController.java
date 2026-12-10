package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.dto.LinhaAgendaDTO;
import com.uem.gestaosalas.model.EstadoDeslocamento;
import com.uem.gestaosalas.model.EstadoOcupacao;
import com.uem.gestaosalas.model.EstadoReserva;
import com.uem.gestaosalas.model.EstadoSala;
import com.uem.gestaosalas.model.Sala;
import com.uem.gestaosalas.repository.*;
import com.uem.gestaosalas.service.AtencaoService;
import com.uem.gestaosalas.service.Ocupacao;
import com.uem.gestaosalas.service.SalaEstadoService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.security.Principal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Controller
public class DashboardController {

    private final SalaRepository salaRepository;
    private final DocenteRepository docenteRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final HorarioRepository horarioRepository;
    private final EstadoSalaRepository estadoSalaRepository;
    private final AdministradorRepository administradorRepository;
    private final SalaEstadoService salaEstadoService;
    private final CursoRepository cursoRepository;
    private final ReservaRepository reservaRepository;
    private final DeslocamentoRepository deslocamentoRepository;
    private final AtencaoService atencaoService;

    private static final String[] MESES = {"Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
            "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"};

    private static final Map<DayOfWeek, String> DIA_JAVA_PARA_TEXTO = Map.of(
            DayOfWeek.MONDAY, "Segunda-feira",
            DayOfWeek.TUESDAY, "Terça-feira",
            DayOfWeek.WEDNESDAY, "Quarta-feira",
            DayOfWeek.THURSDAY, "Quinta-feira",
            DayOfWeek.FRIDAY, "Sexta-feira",
            DayOfWeek.SATURDAY, "Sábado",
            DayOfWeek.SUNDAY, "Domingo"
    );

    public DashboardController(SalaRepository salaRepository,
                                DocenteRepository docenteRepository,
                                DisciplinaRepository disciplinaRepository,
                                HorarioRepository horarioRepository,
                                EstadoSalaRepository estadoSalaRepository,
                                AdministradorRepository administradorRepository,
                                SalaEstadoService salaEstadoService,
                                CursoRepository cursoRepository,
                                ReservaRepository reservaRepository,
                                DeslocamentoRepository deslocamentoRepository,
                                AtencaoService atencaoService) {
        this.cursoRepository = cursoRepository;
        this.reservaRepository = reservaRepository;
        this.deslocamentoRepository = deslocamentoRepository;
        this.atencaoService = atencaoService;
        this.salaRepository = salaRepository;
        this.docenteRepository = docenteRepository;
        this.disciplinaRepository = disciplinaRepository;
        this.horarioRepository = horarioRepository;
        this.estadoSalaRepository = estadoSalaRepository;
        this.administradorRepository = administradorRepository;
        this.salaEstadoService = salaEstadoService;
    }

    @GetMapping("/")
    public String inicio(Model model, Principal principal) {
        String nomeParaSaudacao = administradorRepository.findByUsername(principal.getName())
                .map(admin -> admin.getNomeCompleto())
                .filter(nome -> nome != null && !nome.isBlank())
                .orElse(principal.getName());
        model.addAttribute("nomeUtilizador", nomeParaSaudacao);

        // Cartões de contagem
        model.addAttribute("totalSalas", salaRepository.count());
        model.addAttribute("totalDocentes", docenteRepository.count());
        model.addAttribute("totalDisciplinas", disciplinaRepository.count());
        model.addAttribute("totalHorarios", horarioRepository.count());

        // Resumo de ocupação (livre / agendada / em curso) -- usa o
        // MESMO cálculo que o painel usa, para nunca ficarem
        // desalinhados entre si (ex: o painel mostrar "Agendada"
        // numa sala e o resumo aqui continuar a mostrar "Livre").
        List<EstadoSala> estados = estadoSalaRepository.findAll();
        long livres = 0, agendadas = 0, emCurso = 0;
        for (EstadoSala estadoSala : estados) {
            EstadoOcupacao estadoCalculado = salaEstadoService.calcular(estadoSala).estado();
            switch (estadoCalculado) {
                case LIVRE -> livres++;
                case AGENDADA -> agendadas++;
                case EM_CURSO -> emCurso++;
            }
        }
        model.addAttribute("salasLivres", livres);
        model.addAttribute("salasAgendadas", agendadas);
        model.addAttribute("salasEmCurso", emCurso);

        // Agenda de hoje: aulas fixas (menos as deslocadas para outra sala),
        // aulas deslocadas para aqui e reservas -- o mesmo calculo do painel.
        DayOfWeek diaHoje = LocalDate.now().getDayOfWeek();
        LocalDate hoje = LocalDate.now();
        DateTimeFormatter hhmm = DateTimeFormatter.ofPattern("HH:mm");
        LocalTime agoraHora = LocalTime.now();
        List<LinhaAgendaDTO> agenda = new ArrayList<>();
        for (Sala sala : salaRepository.findAll()) {
            for (Ocupacao o : salaEstadoService.ocupacoes(sala.getId(), hoje)) {
                String detalhe = o.ehAula()
                        ? o.horario().getSiglasCursos() + " " + o.horario().getNivel() + "º ano"
                        : "";
                String etiqueta = o.ehAula()
                        ? (o.deslocadaDe() != null ? "Deslocada de " + o.deslocadaDe() : null)
                        : "Reserva";
                String fase = agoraHora.isAfter(o.fim()) ? "passada"
                        : (!agoraHora.isBefore(o.inicio()) ? "agora" : "depois");
                agenda.add(new LinhaAgendaDTO(o.inicio(),
                        o.inicio().format(hhmm) + " – " + o.fim().format(hhmm),
                        sala.getIdentificador(), o.titulo(), detalhe, etiqueta, fase));
            }
        }
        agenda.sort(Comparator.comparing(LinhaAgendaDTO::inicio).thenComparing(LinhaAgendaDTO::sala));

        model.addAttribute("agendaHoje", agenda);
        model.addAttribute("nomeDiaHoje", DIA_JAVA_PARA_TEXTO.get(diaHoje));

        model.addAttribute("dataExtenso", DIA_JAVA_PARA_TEXTO.get(diaHoje) + ", " + hoje.getDayOfMonth()
                + " de " + MESES[hoje.getMonthValue() - 1] + " de " + hoje.getYear());

        // Cadastros e proximos
        model.addAttribute("totalCursos", cursoRepository.count());
        model.addAttribute("reservasProximas", reservaRepository.findByDataGreaterThanEqualOrderByDataAscHoraInicioAsc(hoje)
                .stream().filter(r -> r.getEstado() == EstadoReserva.ATIVA).count());
        model.addAttribute("deslocamentosProximos", deslocamentoRepository
                .findByDataGreaterThanEqualAndEstado(hoje, EstadoDeslocamento.ATIVO).size());

        // Requer atencao
        model.addAttribute("avisos", atencaoService.avisos(LocalDateTime.now()));

        return "dashboard";
    }
}