package com.uem.gestaosalas.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;

/** Departamento a que pertencem as salas (ex.: DELL, DEMA). */
@Entity
@Table(name = "departamentos")
public class Departamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @NotBlank(message = "A sigla do departamento é obrigatória")
    @Column(nullable = false, length = 20, unique = true)
    private String sigla;

    @NotBlank(message = "O nome do departamento é obrigatório")
    @Column(nullable = false, length = 150)
    private String nome;

    public Departamento() {
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getSigla() { return sigla; }
    public void setSigla(String sigla) { this.sigla = sigla; }
    public String getNome() { return nome; }
    public void setNome(String nome) { this.nome = nome; }
}
