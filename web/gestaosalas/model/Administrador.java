package com.uem.gestaosalas.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

@Entity
@Table(name = "administradores")
public class Administrador {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @NotBlank(message = "O nome de utilizador é obrigatório")
    @Column(nullable = false, unique = true, length = 50)
    private String username;

    @NotBlank(message = "O nome completo é obrigatório")
    @Column(name = "nome_completo", nullable = false, length = 150)
    private String nomeCompleto;

    /** Email para onde vai o codigo de recuperacao da senha. Pode estar vazio em contas antigas. */
    @Email(message = "O email não é válido")
    @Column(length = 150, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(nullable = false)
    private Boolean ativo = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Papel papel = Papel.ADMIN;

    /** Verdadeiro depois de o master repor a senha: tem de a trocar no primeiro acesso. */
    @Column(name = "deve_mudar_senha", nullable = false)
    private Boolean deveMudarSenha = false;

    public Administrador() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getNomeCompleto() {
        return nomeCompleto;
    }

    public void setNomeCompleto(String nomeCompleto) {
        this.nomeCompleto = nomeCompleto;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Boolean getAtivo() {
        return ativo;
    }

    public void setAtivo(Boolean ativo) {
        this.ativo = ativo;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Boolean getDeveMudarSenha() {
        return deveMudarSenha;
    }

    public void setDeveMudarSenha(Boolean deveMudarSenha) {
        this.deveMudarSenha = deveMudarSenha;
    }

    public Papel getPapel() {
        return papel;
    }

    public void setPapel(Papel papel) {
        this.papel = papel;
    }

    public boolean isMaster() {
        return papel == Papel.MASTER;
    }
}