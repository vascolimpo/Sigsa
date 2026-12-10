package com.uem.gestaosalas.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "disciplinas")
public class Disciplina {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @NotBlank(message = "O nome da disciplina é obrigatório")
    @Column(nullable = false, length = 150)
    private String nome;

    @NotBlank(message = "O código da disciplina é obrigatório")
    @Column(nullable = false, length = 20, unique = true)
    private String codigo;

    /**
     * Cada disciplina tem um Regente e ate 2 Assistentes (no maximo 3
     * docentes; o mais comum sao 2). Qualquer um deles pode iniciar e
     * terminar as aulas da disciplina com o seu cartao.
     */
    public static final int MAX_ASSISTENTES = 2;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "regente_id")
    private Docente regente;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "disciplina_assistentes",
            joinColumns = @JoinColumn(name = "disciplina_id"),
            inverseJoinColumns = @JoinColumn(name = "docente_id"))
    private Set<Docente> assistentes = new LinkedHashSet<>();

    public Disciplina() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public String getCodigo() {
        return codigo;
    }

    public void setCodigo(String codigo) {
        this.codigo = codigo;
    }

    public Docente getRegente() {
        return regente;
    }

    public void setRegente(Docente regente) {
        this.regente = regente;
    }

    public Set<Docente> getAssistentes() {
        return assistentes;
    }

    public void setAssistentes(Set<Docente> assistentes) {
        this.assistentes = assistentes;
    }

    /** Regente primeiro, depois os assistentes por ordem alfabetica. */
    public List<Docente> getDocentesOrdenados() {
        List<Docente> todos = new ArrayList<>();
        if (regente != null) {
            todos.add(regente);
        }
        assistentes.stream()
                .filter(a -> regente == null || !a.getId().equals(regente.getId()))
                .sorted(Comparator.comparing(Docente::getNome, String.CASE_INSENSITIVE_ORDER))
                .forEach(todos::add);
        return todos;
    }

    /** Assistentes por ordem alfabetica (para mostrar nas listas). */
    public List<Docente> getAssistentesOrdenados() {
        return assistentes.stream()
                .sorted(Comparator.comparing(Docente::getNome, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }
}
