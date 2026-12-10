package com.uem.gestaosalas.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Codigo de uso unico enviado por email para recuperar a senha.
 * Guarda-se apenas o hash (BCrypt) do codigo, nunca o codigo.
 */
@Entity
@Table(name = "codigos_recuperacao")
public class CodigoRecuperacao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "administrador_id", nullable = false)
    private Integer administradorId;

    @Column(name = "codigo_hash", nullable = false, length = 100)
    private String codigoHash;

    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "expira_em", nullable = false)
    private LocalDateTime expiraEm;

    /** Tentativas erradas feitas com este codigo. */
    @Column(nullable = false)
    private Integer tentativas = 0;

    /** Preenchido quando o codigo foi usado ou invalidado. */
    @Column(name = "usado_em")
    private LocalDateTime usadoEm;

    @Column(name = "ip_pedido", length = 45)
    private String ipPedido;

    public CodigoRecuperacao() {
    }

    public CodigoRecuperacao(Integer administradorId, String codigoHash, LocalDateTime criadoEm,
                             LocalDateTime expiraEm, String ipPedido) {
        this.administradorId = administradorId;
        this.codigoHash = codigoHash;
        this.criadoEm = criadoEm;
        this.expiraEm = expiraEm;
        this.ipPedido = ipPedido;
    }

    public Integer getId() { return id; }
    public Integer getAdministradorId() { return administradorId; }
    public String getCodigoHash() { return codigoHash; }
    public LocalDateTime getCriadoEm() { return criadoEm; }
    public LocalDateTime getExpiraEm() { return expiraEm; }
    public Integer getTentativas() { return tentativas; }
    public void setTentativas(Integer tentativas) { this.tentativas = tentativas; }
    public LocalDateTime getUsadoEm() { return usadoEm; }
    public void setUsadoEm(LocalDateTime usadoEm) { this.usadoEm = usadoEm; }
    public String getIpPedido() { return ipPedido; }
}
