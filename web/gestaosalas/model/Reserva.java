package com.uem.gestaosalas.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * Ocupacao pontual de uma sala, numa data e intervalo concretos
 * (defesa, exame, reuniao, aula extra...). Diferente de um Horario,
 * que se repete todas as semanas.
 *
 * - Com disciplina: o regente e os assistentes controlam a sala com
 *   o cartao (iniciar/terminar), como numa aula normal.
 * - Sem disciplina: nao ha cartao; o estado da sala segue so a hora.
 *
 * "titulo" e texto livre (a ocasiao) e aparece no painel.
 */
@Entity
@Table(name = "reservas")
public class Reserva {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_id", nullable = false)
    private Sala sala;

    @Column(nullable = false)
    private LocalDate data;

    @Column(name = "hora_inicio", nullable = false)
    private LocalTime horaInicio;

    @Column(name = "hora_fim", nullable = false)
    private LocalTime horaFim;

    @Column(nullable = false, length = 150)
    private String titulo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "disciplina_id")
    private Disciplina disciplina;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoReserva estado = EstadoReserva.ATIVA;

    // Momento em que um docente iniciou a reserva com o cartao.
    @Column(name = "iniciada_em")
    private LocalDateTime iniciadaEm;

    @Column(name = "criada_em", insertable = false, updatable = false)
    private LocalDateTime criadaEm;

    @Column(name = "criada_por", length = 50)
    private String criadaPor;

    public Reserva() {
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Sala getSala() { return sala; }
    public void setSala(Sala sala) { this.sala = sala; }
    public LocalDate getData() { return data; }
    public void setData(LocalDate data) { this.data = data; }
    public LocalTime getHoraInicio() { return horaInicio; }
    public void setHoraInicio(LocalTime horaInicio) { this.horaInicio = horaInicio; }
    public LocalTime getHoraFim() { return horaFim; }
    public void setHoraFim(LocalTime horaFim) { this.horaFim = horaFim; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public Disciplina getDisciplina() { return disciplina; }
    public void setDisciplina(Disciplina disciplina) { this.disciplina = disciplina; }
    public EstadoReserva getEstado() { return estado; }
    public void setEstado(EstadoReserva estado) { this.estado = estado; }
    public LocalDateTime getIniciadaEm() { return iniciadaEm; }
    public void setIniciadaEm(LocalDateTime iniciadaEm) { this.iniciadaEm = iniciadaEm; }
    public LocalDateTime getCriadaEm() { return criadaEm; }
    public String getCriadaPor() { return criadaPor; }
    public void setCriadaPor(String criadaPor) { this.criadaPor = criadaPor; }
}
