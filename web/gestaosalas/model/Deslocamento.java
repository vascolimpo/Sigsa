package com.uem.gestaosalas.model;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Muda UMA ocorrencia de uma aula fixa para outra sala, numa data
 * concreta. O horario fixo mantem-se igual nas restantes semanas.
 * O dia e a hora nao mudam: so a sala.
 */
@Entity
@Table(name = "deslocamentos")
public class Deslocamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "horario_id", nullable = false)
    private Horario horario;

    @Column(nullable = false)
    private LocalDate data;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sala_destino_id", nullable = false)
    private Sala salaDestino;

    @Column(length = 200)
    private String motivo;

    /** Reserva que obrigou a deslocar esta aula (so quando criado pela reserva). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_origem_id")
    private Reserva reservaOrigem;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoDeslocamento estado = EstadoDeslocamento.ATIVO;

    @Column(name = "criado_em", insertable = false, updatable = false)
    private LocalDateTime criadoEm;

    @Column(name = "criado_por", length = 50)
    private String criadoPor;

    public Deslocamento() {
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public Horario getHorario() { return horario; }
    public void setHorario(Horario horario) { this.horario = horario; }
    public LocalDate getData() { return data; }
    public void setData(LocalDate data) { this.data = data; }
    public Sala getSalaDestino() { return salaDestino; }
    public void setSalaDestino(Sala salaDestino) { this.salaDestino = salaDestino; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public Reserva getReservaOrigem() { return reservaOrigem; }
    public void setReservaOrigem(Reserva reservaOrigem) { this.reservaOrigem = reservaOrigem; }
    public EstadoDeslocamento getEstado() { return estado; }
    public void setEstado(EstadoDeslocamento estado) { this.estado = estado; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public String getCriadoPor() { return criadoPor; }
    public void setCriadoPor(String criadoPor) { this.criadoPor = criadoPor; }
}
