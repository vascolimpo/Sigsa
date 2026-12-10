package com.uem.gestaosalas.model;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Uma linha do registo de auditoria: quem fez o que, quando e de onde.
 * So se acrescentam linhas; nunca se alteram. As muito antigas sao apagadas
 * pela tarefa agendada de AuditoriaService.
 *
 * accao:      LOGIN, LOGIN_FALHADO, LOGIN_BLOQUEADO, LOGOUT, CRIAR, EDITAR, REMOVER, CANCELAR, ANULAR, EXPORTAR, IMPRIMIR, ACESSO_NEGADO
 * resultado:  OK (feito), RECUSADO (o sistema nao o fez: validacao ou regra), ERRO (falha do servidor)
 */
@Entity
@Table(name = "auditoria")
public class Auditoria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "data_hora", nullable = false)
    private LocalDateTime dataHora;

    @Column(length = 60)
    private String utilizador;

    @Column(length = 45)
    private String ip;

    @Column(nullable = false, length = 20)
    private String accao;

    @Column(length = 255)
    private String detalhe;

    @Column(nullable = false, length = 10)
    private String resultado;

    public Auditoria() {
    }

    public Auditoria(LocalDateTime dataHora, String utilizador, String ip, String accao, String detalhe, String resultado) {
        this.dataHora = dataHora;
        this.utilizador = cortar(utilizador, 60);
        this.ip = cortar(ip, 45);
        this.accao = accao;
        this.detalhe = cortar(detalhe, 255);
        this.resultado = resultado;
    }

    private static String cortar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    public Integer getId() { return id; }
    public LocalDateTime getDataHora() { return dataHora; }
    public String getUtilizador() { return utilizador; }
    public String getIp() { return ip; }
    public String getAccao() { return accao; }
    public String getDetalhe() { return detalhe; }
    public String getResultado() { return resultado; }

    /** Nome da accao para mostrar na pagina. */
    public String getAccaoTexto() {
        switch (accao) {
            case "LOGIN": return "Início de sessão";
            case "LOGIN_FALHADO": return "Login falhado";
            case "LOGIN_BLOQUEADO": return "Login bloqueado";
            case "LOGOUT": return "Fim de sessão";
            case "CRIAR": return "Criar";
            case "EDITAR": return "Editar";
            case "REMOVER": return "Remover";
            case "CANCELAR": return "Cancelar";
            case "ANULAR": return "Anular";
            case "EXPORTAR": return "Exportar";
            case "IMPRIMIR": return "Imprimir / PDF";
            case "ACESSO_NEGADO": return "Acesso negado";
            case "RECUP_PEDIDO": return "Recuperação: pedido";
            case "RECUP_EMAIL": return "Recuperação: email";
            case "RECUP_CODIGO": return "Recuperação: código";
            case "RECUP_CONCLUIDA": return "Recuperação concluída";
            case "REPOR_SENHA": return "Senha reposta (master)";
            case "TROCA_SENHA": return "Senha alterada";
            default: return accao;
        }
    }

    public String getResultadoTexto() {
        switch (resultado) {
            case "OK": return "Concluído";
            case "RECUSADO": return "Não efectuado";
            case "TESTE": return "Modo de teste";
            default: return "Erro";
        }
    }

    /** Classe CSS do selo (as mesmas cores dos estados das salas). */
    public String getSelo() {
        switch (resultado) {
            case "OK": return "selo-livre";
            case "RECUSADO": return "selo-agendada";
            default: return "selo-em-curso";
        }
    }
}
