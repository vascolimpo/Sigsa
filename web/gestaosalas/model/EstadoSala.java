package com.uem.gestaosalas.model;

import jakarta.persistence.*;
import org.springframework.data.domain.Persistable;

import java.time.LocalDateTime;

/**
 * Guarda o estado "ao vivo" de uma sala (livre / agendada / em curso),
 * separado da tabela "salas" porque este estado muda constantemente
 * (a cada leitura RFID e a cada heartbeat do ESP32), enquanto os
 * dados estruturais da sala quase nunca mudam.
 *
 * A chave primaria (sala_id) e tambem chave estrangeira para "salas"
 * -- e uma relacao 1 para 1 pela mesma coluna (via @MapsId).
 *
 * IMPORTANTE: esta entidade implementa Persistable<Integer>. Sem
 * isto, o Spring Data JPA decide se deve "criar" ou "actualizar"
 * olhando apenas se o ID esta null -- mas aqui o ID (salaId) e
 * preenchido manualmente em setSala() ANTES de gravar, o que faz
 * o Spring Data pensar que a entidade ja existe e tentar um
 * "merge" em vez de "persist", causando um erro do Hibernate
 * (AssertionFailure: null identifier) ao criar uma sala nova.
 * Persistable resolve isto ao controlarmos explicitamente quando
 * a entidade e considerada "nova".
 */
@Entity
@Table(name = "estado_salas")
public class EstadoSala implements Persistable<Integer> {

    @Id
    @Column(name = "sala_id")
    private Integer salaId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "sala_id")
    private Sala sala;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoOcupacao estado = EstadoOcupacao.LIVRE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "horario_atual_id")
    private Horario horarioAtual;

    // Docente que iniciou a aula em curso (pode ser qualquer um dos
    // docentes da disciplina, nao necessariamente o do horario).
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "docente_atual_id")
    private Docente docenteAtual;

    // Reserva (sem ser aula fixa) que um docente iniciou com o cartao.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reserva_atual_id")
    private Reserva reservaAtual;

    @Column(name = "dispositivo_online", nullable = false)
    private Boolean dispositivoOnline = false;

    @Column(name = "ultimo_heartbeat")
    private LocalDateTime ultimoHeartbeat;

    @Column(name = "atualizado_em", insertable = false, updatable = false)
    private LocalDateTime atualizadoEm;

    // Controla explicitamente se esta instancia ainda nao foi
    // gravada na base de dados. Comeca "true" (nova); passa a
    // "false" assim que e persistida ou lida da base de dados.
    @Transient
    private boolean novaEntidade = true;

    public EstadoSala() {
    }

    @Override
    public Integer getId() {
        return salaId;
    }

    @Override
    public boolean isNew() {
        return novaEntidade;
    }

    @PostPersist
    @PostLoad
    void marcarComoExistente() {
        this.novaEntidade = false;
    }

    public Integer getSalaId() {
        return salaId;
    }

    public Sala getSala() {
        return sala;
    }

    public void setSala(Sala sala) {
        this.sala = sala;
        this.salaId = (sala != null) ? sala.getId() : null;
    }

    public EstadoOcupacao getEstado() {
        return estado;
    }

    public void setEstado(EstadoOcupacao estado) {
        this.estado = estado;
    }

    public Horario getHorarioAtual() {
        return horarioAtual;
    }

    public void setHorarioAtual(Horario horarioAtual) {
        this.horarioAtual = horarioAtual;
    }

    public Docente getDocenteAtual() {
        return docenteAtual;
    }

    public void setDocenteAtual(Docente docenteAtual) {
        this.docenteAtual = docenteAtual;
    }

    public Reserva getReservaAtual() {
        return reservaAtual;
    }

    public void setReservaAtual(Reserva reservaAtual) {
        this.reservaAtual = reservaAtual;
    }

    /** Volta ao estado "livre", sem aula, reserva nem docente associados. */
    public void libertar() {
        this.estado = EstadoOcupacao.LIVRE;
        this.horarioAtual = null;
        this.reservaAtual = null;
        this.docenteAtual = null;
    }

    public Boolean getDispositivoOnline() {
        return dispositivoOnline;
    }

    public void setDispositivoOnline(Boolean dispositivoOnline) {
        this.dispositivoOnline = dispositivoOnline;
    }

    public LocalDateTime getUltimoHeartbeat() {
        return ultimoHeartbeat;
    }

    public void setUltimoHeartbeat(LocalDateTime ultimoHeartbeat) {
        this.ultimoHeartbeat = ultimoHeartbeat;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }
}