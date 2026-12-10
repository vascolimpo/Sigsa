package com.uem.gestaosalas.controller;

import com.uem.gestaosalas.model.*;
import com.uem.gestaosalas.repository.*;
import com.uem.gestaosalas.service.GrelhaHorario;
import com.uem.gestaosalas.service.GrelhaHorarioService;
import com.uem.gestaosalas.service.ValidacaoHorarioService;
import org.springframework.format.annotation.DateTimeFormat;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.beans.PropertyEditorSupport;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Controller
@RequestMapping("/horarios")
public class HorarioController {

    private final HorarioRepository horarioRepository;
    private final SalaRepository salaRepository;
    private final DisciplinaRepository disciplinaRepository;
    private final DocenteRepository docenteRepository;
    private final CursoRepository cursoRepository;
    private final GrelhaHorarioService grelhaService;
    private final ValidacaoHorarioService validacaoHorarioService;

    public HorarioController(HorarioRepository horarioRepository,
                              SalaRepository salaRepository,
                              DisciplinaRepository disciplinaRepository,
                              DocenteRepository docenteRepository,
                              CursoRepository cursoRepository,
                              GrelhaHorarioService grelhaService,
                              ValidacaoHorarioService validacaoHorarioService) {
        this.grelhaService = grelhaService;
        this.validacaoHorarioService = validacaoHorarioService;
        this.horarioRepository = horarioRepository;
        this.salaRepository = salaRepository;
        this.disciplinaRepository = disciplinaRepository;
        this.docenteRepository = docenteRepository;
        this.cursoRepository = cursoRepository;
    }

    /**
     * Ensina ao Spring como converter o valor de cada dropdown do
     * formulário (um ID, ex: "3") de volta para a entidade completa
     * correspondente (Sala, Disciplina, Docente, Curso). Sem isto,
     * o Spring não sabe transformar o texto do <select> num objecto
     * Java, e a gravação do formulário falha.
     */
    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(Sala.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String texto) {
                setValue((texto == null || texto.isBlank())
                        ? null
                        : salaRepository.findById(Integer.valueOf(texto)).orElse(null));
            }
            @Override
            public String getAsText() {
                Sala s = (Sala) getValue();
                return (s != null && s.getId() != null) ? s.getId().toString() : "";
            }
        });
        binder.registerCustomEditor(Disciplina.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String texto) {
                setValue((texto == null || texto.isBlank())
                        ? null
                        : disciplinaRepository.findById(Integer.valueOf(texto)).orElse(null));
            }
            @Override
            public String getAsText() {
                Disciplina d = (Disciplina) getValue();
                return (d != null && d.getId() != null) ? d.getId().toString() : "";
            }
        });
        binder.registerCustomEditor(Docente.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String texto) {
                setValue((texto == null || texto.isBlank())
                        ? null
                        : docenteRepository.findById(Integer.valueOf(texto)).orElse(null));
            }
            @Override
            public String getAsText() {
                Docente doc = (Docente) getValue();
                return (doc != null && doc.getId() != null) ? doc.getId().toString() : "";
            }
        });
        binder.registerCustomEditor(Curso.class, new PropertyEditorSupport() {
            @Override
            public void setAsText(String texto) {
                setValue((texto == null || texto.isBlank())
                        ? null
                        : cursoRepository.findById(Integer.valueOf(texto)).orElse(null));
            }
            @Override
            public String getAsText() {
                Curso c = (Curso) getValue();
                return (c != null && c.getId() != null) ? c.getId().toString() : "";
            }
        });
    }

    @GetMapping
    public String listar(@RequestParam(defaultValue = "grelha") String vista,
                         @RequestParam(defaultValue = "sala") String por,
                         @RequestParam(required = false) Integer sala,
                         @RequestParam(required = false) Integer curso,
                         @RequestParam(required = false) Integer nivel,
                         @RequestParam(required = false) String turno,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate semana,
                         Model model) {
        boolean grelha = !"lista".equals(vista);
        model.addAttribute("vista", grelha ? "grelha" : "lista");
        if (!grelha) {
            model.addAttribute("horarios", horarioRepository.findAll());
            return "horarios/lista";
        }

        LocalDateTime agora = LocalDateTime.now();
        LocalDate segunda = GrelhaHorarioService.segundaDe(semana != null ? semana : agora.toLocalDate());
        boolean porCurso = "curso".equals(por);
        List<Sala> salas = salaRepository.findAll();
        List<Curso> cursos = cursoRepository.findAll();
        model.addAttribute("salas", salas);
        model.addAttribute("cursos", cursos);
        model.addAttribute("por", porCurso ? "curso" : "sala");
        model.addAttribute("semanaIso", segunda.toString());

        String selecao;
        GrelhaHorario g = null;
        if (!porCurso) {
            Sala escolhida = salas.stream().filter(x -> x.getId().equals(sala)).findFirst()
                    .orElse(salas.isEmpty() ? null : salas.get(0));
            if (escolhida != null) {
                model.addAttribute("salaSel", escolhida.getId());
                g = grelhaService.porSala(escolhida, segunda, agora);
                selecao = "por=sala&sala=" + escolhida.getId();
            } else {
                selecao = "por=sala";
            }
        } else {
            Curso escolhido = cursos.stream().filter(x -> x.getId().equals(curso)).findFirst()
                    .orElse(cursos.isEmpty() ? null : cursos.get(0));
            int nivelSel = nivel != null ? nivel : 1;
            Turno turnoSel = "POS_LABORAL".equals(turno) ? Turno.POS_LABORAL : Turno.LABORAL;
            model.addAttribute("nivelSel", nivelSel);
            model.addAttribute("turnoSel", turnoSel.name());
            if (escolhido != null) {
                model.addAttribute("cursoSel", escolhido.getId());
                g = grelhaService.porTurma(escolhido.getId(), nivelSel, turnoSel, segunda, agora);
                selecao = "por=curso&curso=" + escolhido.getId() + "&nivel=" + nivelSel + "&turno=" + turnoSel.name();
            } else {
                selecao = "por=curso";
            }
        }
        String base = "/horarios?vista=grelha&" + selecao + "&semana=";
        model.addAttribute("grelha", g);
        model.addAttribute("urlAnterior", base + segunda.minusWeeks(1));
        model.addAttribute("urlSeguinte", base + segunda.plusWeeks(1));
        model.addAttribute("urlHoje", base + GrelhaHorarioService.segundaDe(agora.toLocalDate()));
        DateTimeFormatter dm = DateTimeFormatter.ofPattern("dd/MM");
        model.addAttribute("semanaTexto", segunda.format(dm) + " – " + segunda.plusDays(5).format(dm) + "/" + segunda.plusDays(5).getYear());
        model.addAttribute("estaSemana", segunda.equals(GrelhaHorarioService.segundaDe(agora.toLocalDate())));
        return "horarios/lista";
    }

    @GetMapping("/novo")
    public String formNovo(Model model) {
        Horario novo = new Horario();
        model.addAttribute("horario", novo);
        carregarListasDeApoio(model, novo);
        return "horarios/formulario";
    }

    @GetMapping("/{id}/editar")
    public String formEditar(@PathVariable Integer id, Model model) {
        Horario horario = horarioRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Horário não encontrado: " + id));
        model.addAttribute("horario", horario);
        carregarListasDeApoio(model, horario);
        return "horarios/formulario";
    }

    @PostMapping
    public String salvar(@Valid @ModelAttribute("horario") Horario horario,
                          BindingResult resultado,
                          @RequestParam(required = false) String confirmarDocente,
                          Model model,
                          RedirectAttributes redirectAttributes) {

        // Validação adicional: hora_fim > hora_inicio (espelha a
        // CHECK constraint chk_horario_valido do schema.sql)
        if (!resultado.hasErrors() && !horario.isIntervaloValido()) {
            resultado.rejectValue("horaFim", "intervalo.invalido",
                    "A hora de fim deve ser depois da hora de início.");
        }

        // Validação de conflito: a mesma sala não pode ter dois
        // horários que se sobrepõem no mesmo dia da semana.
        if (!resultado.hasErrors()) {
            boolean conflito = existeConflito(horario);
            if (conflito) {
                resultado.rejectValue("horaInicio", "horario.conflito",
                        "Já existe um horário nesta sala, neste dia, que se sobrepõe a este período.");
            }
        }

        // O docente do horario tem de ser um dos docentes da disciplina
        // (se a disciplina ainda nao tiver docentes associados, aceita-se).
        if (!resultado.hasErrors() && !docentePertenceADisciplina(horario)) {
            resultado.rejectValue("docente", "docente.fora.disciplina",
                    "Este docente não pertence à disciplina escolhida. "
                    + "Associe-o primeiro à disciplina (menu Disciplinas).");
        }

        // Cursos extra (aula partilhada): sem vazios e sem repetir o curso principal
        horario.getCursosExtra().removeIf(c -> c == null
                || (horario.getCurso() != null && c.getId().equals(horario.getCurso().getId())));

        // Turma repetida, choques com reservas e aulas deslocadas (bloqueiam) e docente
        // com outra aula a mesma hora (so avisa; o administrador confirma)
        List<String> avisosDocente = List.of();
        if (!resultado.hasErrors()) {
            ValidacaoHorarioService.Resultado v = validacaoHorarioService.verificar(horario, LocalDate.now());
            v.bloqueios().forEach(m -> resultado.reject("horario.choque", m));
            avisosDocente = v.avisosDocente();
        }
        if (!resultado.hasErrors() && !avisosDocente.isEmpty()) {
            String chave = chaveConfirmacao(horario);
            if (!chave.equals(confirmarDocente)) {
                model.addAttribute("avisosDocente", avisosDocente);
                model.addAttribute("chaveConfirmacao", chave);
                carregarListasDeApoio(model, horario);
                return "horarios/formulario";
            }
        }
        if (resultado.hasErrors()) {
            carregarListasDeApoio(model, horario);
            return "horarios/formulario";
        }

        horarioRepository.save(horario);
        redirectAttributes.addFlashAttribute("mensagem", "Horário guardado com sucesso.");
        return "redirect:/horarios";
    }

    @PostMapping("/{id}/remover")
    public String remover(@PathVariable Integer id, RedirectAttributes redirectAttributes) {
        String bloqueio = validacaoHorarioService.bloqueioRemocao(id, LocalDate.now());
        if (bloqueio != null) {
            redirectAttributes.addFlashAttribute("erro", bloqueio);
            return "redirect:/horarios";
        }
        try {
            horarioRepository.deleteById(id);
            redirectAttributes.addFlashAttribute("mensagem", "Horário removido.");
        } catch (DataIntegrityViolationException e) {
            // Acontece se este horário ainda estiver referenciado como
            // "horario_atual_id" em estado_salas (protecao ON DELETE
            // SET NULL deveria evitar isto, mas fica como salvaguarda).
            redirectAttributes.addFlashAttribute("erro",
                    "Não foi possível remover este horário.");
        }
        return "redirect:/horarios";
    }

    /**
     * Verifica se o horário a gravar entra em conflito com outro já
     * existente na mesma sala e dia da semana (sobreposição de
     * hora_inicio/hora_fim). Ignora o próprio registo quando se trata
     * de uma edição (para não entrar em "conflito consigo mesmo").
     */
    private boolean existeConflito(Horario horario) {
        List<Horario> horariosNaMesmaSalaEDia = horarioRepository
                .findBySalaIdAndDiaSemana(horario.getSala().getId(), horario.getDiaSemana());

        for (Horario existente : horariosNaMesmaSalaEDia) {
            boolean mesmoRegisto = horario.getId() != null && horario.getId().equals(existente.getId());
            if (mesmoRegisto) {
                continue;
            }
            boolean sobrepoe = horario.getHoraInicio().isBefore(existente.getHoraFim())
                    && existente.getHoraInicio().isBefore(horario.getHoraFim());
            if (sobrepoe) {
                return true;
            }
        }
        return false;
    }

    private boolean docentePertenceADisciplina(Horario horario) {
        List<Docente> docentesDaDisciplina = horario.getDisciplina().getDocentesOrdenados();
        if (docentesDaDisciplina.isEmpty()) {
            return true;
        }
        return docentesDaDisciplina.stream()
                .anyMatch(d -> d.getId().equals(horario.getDocente().getId()));
    }

    /** So vale para estes dados: se o administrador os alterar, tem de confirmar de novo. */
    private static String chaveConfirmacao(Horario h) {
        return (h.getDocente() != null ? h.getDocente().getId() : "") + "|" + h.getDiaSemana() + "|"
                + h.getHoraInicio() + "|" + h.getHoraFim();
    }

    private void carregarListasDeApoio(Model model, Horario horario) {
        carregarListasDeApoio(model);
        List<Integer> idsExtra = new java.util.ArrayList<>();
        for (Curso c : horario.getCursosExtra()) {
            if (c != null) {
                idsExtra.add(c.getId());
            }
        }
        model.addAttribute("idsExtra", idsExtra);
        // Disciplina -> cursos extra do seu horario partilhado mais recente (para pre-preencher)
        java.util.Map<Integer, String> extrasPorDisciplina = new java.util.HashMap<>();
        horarioRepository.findAll().stream()
                .filter(x -> !x.getCursosExtra().isEmpty())
                .sorted(java.util.Comparator.comparing(Horario::getId))
                .forEach(x -> extrasPorDisciplina.put(x.getDisciplina().getId(),
                        x.getCursosExtra().stream().map(c -> String.valueOf(c.getId()))
                                .collect(java.util.stream.Collectors.joining(","))));
        model.addAttribute("extrasPorDisciplina", extrasPorDisciplina);
    }

    private void carregarListasDeApoio(Model model) {
        model.addAttribute("salas", salaRepository.findAll());
        model.addAttribute("disciplinas", disciplinaRepository.findAll());
        model.addAttribute("docentes", docenteRepository.findAll());
        model.addAttribute("cursos", cursoRepository.findAll());
        model.addAttribute("diasSemana", DiaSemana.values());
        model.addAttribute("turnos", Turno.values());
    }
}
