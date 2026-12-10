package com.uem.gestaosalas.service;

/** Erro de validacao que deve ser mostrado ao administrador tal como esta. */
public class RegraNegocioException extends RuntimeException {
    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}
