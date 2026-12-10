package com.uem.gestaosalas.util;

import java.security.SecureRandom;

/**
 * Geracao e validacao de segredos (codigo de recuperacao, senha temporaria, regra de senha).
 * Classe sem dependencias do Spring, para poder ser testada isoladamente.
 */
public final class GeradorSegredos {

    /** Tamanho minimo de uma senha definida na recuperacao ou na troca obrigatoria. */
    public static final int SENHA_MINIMA = 8;

    // Sem caracteres que se confundem ao ler (0/O, 1/l/I).
    private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz";
    private static final String DIGITOS = "23456789";
    /** Caracteres especiais aceites e usados nas senhas temporarias. */
    public static final String ESPECIAIS = "!@#$%&*?+-=_.,;:";
    private static final String ESPECIAIS_TEMP = "!@#$%&*?+-=";

    private GeradorSegredos() {
    }

    /** Codigo numerico com zeros a esquerda, por exemplo "042917". */
    public static String codigoNumerico(SecureRandom random, int digitos) {
        StringBuilder sb = new StringBuilder(digitos);
        for (int i = 0; i < digitos; i++) {
            sb.append(random.nextInt(10));
        }
        return sb.toString();
    }

    /** Senha temporaria: sempre com letra, digito e carácter especial, sem caracteres ambiguos. */
    public static String senhaTemporaria(SecureRandom random, int tamanho) {
        int n = Math.max(tamanho, 8);
        String todos = LETRAS + DIGITOS;
        char[] c = new char[n];
        c[0] = LETRAS.charAt(random.nextInt(LETRAS.length()));
        c[1] = DIGITOS.charAt(random.nextInt(DIGITOS.length()));
        c[2] = ESPECIAIS_TEMP.charAt(random.nextInt(ESPECIAIS_TEMP.length()));
        for (int i = 3; i < n; i++) {
            c[i] = todos.charAt(random.nextInt(todos.length()));
        }
        // mistura (Fisher-Yates) para a letra e o digito garantidos nao ficarem sempre no inicio
        for (int i = n - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char t = c[i];
            c[i] = c[j];
            c[j] = t;
        }
        return new String(c);
    }

    /** Devolve a mensagem de erro, ou null se a senha serve. */
    public static String validarSenha(String senha, String username) {
        if (senha == null || senha.length() < SENHA_MINIMA) {
            return "A senha deve ter pelo menos " + SENHA_MINIMA + " caracteres, com letras, números e um carácter especial.";
        }
        boolean letra = false;
        boolean digito = false;
        boolean especial = false;
        for (char ch : senha.toCharArray()) {
            if (Character.isLetter(ch)) {
                letra = true;
            } else if (Character.isDigit(ch)) {
                digito = true;
            } else if (!Character.isWhitespace(ch)) {
                especial = true;
            }
        }
        if (!letra || !digito || !especial) {
            return "A senha deve ter letras, números e pelo menos um carácter especial (por exemplo ! @ # $ %).";
        }
        if (username != null && senha.trim().equalsIgnoreCase(username.trim())) {
            return "A senha não pode ser igual ao nome de utilizador.";
        }
        return null;
    }
}
