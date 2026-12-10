package com.uem.gestaosalas.service;

/** Uma aula que iria para uma sala com menos lugares do que a sala onde esta marcada. */
public record AvisoCapacidade(String disciplina, String salaOrigem, Integer capacidadeOrigem,
                              String salaDestino, Integer capacidadeDestino) {

    public String texto() {
        return "A sala " + salaDestino + " tem " + capacidadeDestino + " lugares, menos do que a sala atual "
                + salaOrigem + " (" + capacidadeOrigem + " lugares). Aula: " + disciplina + ".";
    }

    // getX() explicitos: o Thymeleaf le estes campos nas paginas.
    public String getDisciplina() { return disciplina; }
    public String getSalaOrigem() { return salaOrigem; }
    public Integer getCapacidadeOrigem() { return capacidadeOrigem; }
    public String getSalaDestino() { return salaDestino; }
    public Integer getCapacidadeDestino() { return capacidadeDestino; }
    public String getTexto() { return texto(); }
}
