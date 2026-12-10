package com.uem.gestaosalas.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Entity
@Table(name = "horarios")
public class Horario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @NotNull(message = "A sala é obrigatória")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @NotNull(message = "A disciplina é obrigatória")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "disciplina_id", nullable = false)
    private Disciplina disciplina;

    @NotNull(message = "O docente é obrigatório")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "docente_id", nullable = false)
    private Docente docente;

    @NotNull(message = "O curso é obrigatório")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "curso_id", nullable = false)
    private Curso curso;

    // Ano/nivel do curso (1 a 6). O significado exato depende do
    // turno -- laboral vai ate ao 5o ano, pos-laboral ate ao 6o --
    // por isso o campo "turno" abaixo e guardado explicitamente.
    @NotNull(message = "O nível é obrigatório")
    @Min(value = 1, message = "O nível mínimo é 1")
    @Max(value = 6, message = "O nível máximo é 6")
    @Column(nullable = false, columnDefinition = "TINYINT")
     private Integer nivel;

    @NotNull(message = "O turno é obrigatório")
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Turno turno;

    @NotNull(message = "O dia da semana é obrigatório")
    @Enumerated(EnumType.STRING)
    @Column(name = "dia_semana", nullable = false, length = 20)
    private DiaSemana diaSemana;

    @NotNull(message = "A hora de início é obrigatória")
    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @NotNull(message = "A hora de fim é obrigatória")
    @Column(name = "hora_fim", nullable = false)
    private LocalTime horaFim;

    /**
     * Aula partilhada: outros cursos que assistem a esta mesma aula (mesmo nivel e turno).
     * O curso principal continua em "curso".
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "horario_cursos_extra",
            joinColumns = @JoinColumn(name = "horario_id"),
            inverseJoinColumns = @JoinColumn(name = "curso_id"))
    private Set<Curso> cursosExtra = new LinkedHashSet<>();

    public Horario() {
    }

    public Set<Curso> getCursosExtra() {
        return cursosExtra;
    }

    public void setCursosExtra(Set<Curso> cursosExtra) {
        this.cursosExtra = cursosExtra == null ? new LinkedHashSet<>() : cursosExtra;
    }

    /** O curso principal e os cursos extra (o principal primeiro, os outros por sigla). */
    public List<Curso> getCursosTodos() {
        List<Curso> todos = new ArrayList<>();
        if (curso != null) {
            todos.add(curso);
        }
        cursosExtra.stream()
                .filter(Objects::nonNull)
                .filter(c -> curso == null || !Objects.equals(c.getId(), curso.getId()))
                .sorted(Comparator.comparing(Curso::getSigla, String.CASE_INSENSITIVE_ORDER))
                .forEach(todos::add);
        return todos;
    }

    /** "EE" ou, numa aula partilhada, "EE + EM + EC". */
    public String getSiglasCursos() {
        return getCursosTodos().stream().map(Curso::getSigla).collect(Collectors.joining(" + "));
    }

    /** Siglas separadas por "|" (para os filtros das tabelas). */
    public String getSiglasFiltro() {
        return getCursosTodos().stream().map(Curso::getSigla).collect(Collectors.joining("|"));
    }

    /** True se este curso assiste a esta aula (como principal ou extra). */
    public boolean temCurso(Integer cursoId) {
        return cursoId != null && getCursosTodos().stream().anyMatch(c -> cursoId.equals(c.getId()));
    }

    /**
     * Validacao adicional em Java, espelhando a CHECK constraint
     * "chk_horario_valido" definida em schema.sql. Mantida aqui
     * para dar feedback ao utilizador antes mesmo de tentar
     * gravar na base de dados.
     */
    public boolean isIntervaloValido() {
        return horaInicio != null && horaFim != null && horaFim.isAfter(horaInicio);
    }

    // ---------------- Getters e Setters ----------------

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
    }

    public Disciplina getDisciplina() {
        return disciplina;
    }

    public void setDisciplina(Disciplina disciplina) {
        this.disciplina = disciplina;
    }

    public Docente getDocente() {
        return docente;
    }

    public void setDocente(Docente docente) {
        this.docente = docente;
    }

    public Curso getCurso() {
        return curso;
    }

    public void setCurso(Curso curso) {
        this.curso = curso;
    }

    public Integer getNivel() {
        return nivel;
    }

    public void setNivel(Integer nivel) {
        this.nivel = nivel;
    }

    public Turno getTurno() {
        return turno;
    }

    public void setTurno(Turno turno) {
        this.turno = turno;
    }

    public DiaSemana getDiaSemana() {
        return diaSemana;
    }

    public void setDiaSemana(DiaSemana diaSemana) {
        this.diaSemana = diaSemana;
    }

    public LocalTime getHoraInicio() {
        return horaInicio;
    }

    public void setHoraInicio(LocalTime horaInicio) {
        this.horaInicio = horaInicio;
    }

    public LocalTime getHoraFim() {
        return horaFim;
    }

    public void setHoraFim(LocalTime horaFim) {
        this.horaFim = horaFim;
    }
}
