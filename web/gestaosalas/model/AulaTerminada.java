package com.uem.gestaosalas.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Uma aula fixa que o docente terminou com o cartao, num dia concreto. Serve para a sala
 * nao voltar a "Agendada" (nem a aula poder ser reiniciada) durante o resto do horario.
 * Uma linha por aula e por dia; as antigas sao apagadas pela tarefa agendada.
 */
@Entity
@Table(name = "aulas_terminadas")
public class AulaTerminada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "horario_id", nullable = false)
    private Horario horario;

    /** O mesmo valor da coluna acima, so para leitura (evita carregar o horario para saber o id). */
    @Column(name = "horario_id", insertable = false, updatable = false)
    private Integer horarioId;

    @Column(nullable = false)
    private LocalDate data;

    @Column(name = "terminada_em", nullable = false)
    private LocalDateTime terminadaEm;

    public AulaTerminada() {
    }

    public AulaTerminada(Horario horario, LocalDate data, LocalDateTime terminadaEm) {
        this.horario = horario;
        this.data = data;
        this.terminadaEm = terminadaEm;
    }

    public Integer getId() { return id; }
    public Horario getHorario() { return horario; }
    public Integer getHorarioId() { return horarioId != null ? horarioId : (horario != null ? horario.getId() : null); }
    public LocalDate getData() { return data; }
    public LocalDateTime getTerminadaEm() { return terminadaEm; }
}
