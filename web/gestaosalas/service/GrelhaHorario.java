package com.uem.gestaosalas.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Semana desenhada em grelha (colunas = dias, linhas = horas) para a pagina de horarios.
 * Os blocos ja vem com a posicao em pixels e em percentagem da largura da coluna.
 */
public final class GrelhaHorario {

    public static final int PX_POR_HORA = 52;

    /** Um bloco: aula, reserva, aula deslocada para esta sala ou aula que saiu desta sala. */
    public static final class Bloco {
        private final String tipo;      // aula | reserva | deslocada-dentro | deslocada-fora
        private final int inicioMin;
        private final int fimMin;
        private final String titulo;
        private final String detalhe;
        private int topo;
        private int altura;
        private int esquerda;           // % da largura da coluna
        private int largura;            // %

        public Bloco(String tipo, int inicioMin, int fimMin, String titulo, String detalhe) {
            this.tipo = tipo;
            this.inicioMin = inicioMin;
            this.fimMin = fimMin;
            this.titulo = titulo;
            this.detalhe = detalhe;
            this.esquerda = 0;
            this.largura = 100;
        }

        public String getTipo() { return tipo; }
        public String getHora() {
            return String.format("%02d:%02d–%02d:%02d", inicioMin / 60, inicioMin % 60, fimMin / 60, fimMin % 60);
        }
        public int getInicioMin() { return inicioMin; }
        public int getFimMin() { return fimMin; }
        public String getTitulo() { return titulo; }
        public String getDetalhe() { return detalhe; }
        public int getTopo() { return topo; }
        public int getAltura() { return altura; }
        public int getEsquerda() { return esquerda; }
        public int getLargura() { return largura; }
        void posicionar(int topo, int altura) { this.topo = topo; this.altura = altura; }
        void faixa(int esquerda, int largura) { this.esquerda = esquerda; this.largura = largura; }
    }

    public static final class Dia {
        private final LocalDate data;
        private final String nome;
        private final String dataTexto;
        private final boolean hoje;
        private final List<Bloco> blocos = new ArrayList<>();
        private Integer agoraTopo;      // linha vermelha "agora", so no dia de hoje

        public Dia(LocalDate data, String nome, String dataTexto, boolean hoje) {
            this.data = data;
            this.nome = nome;
            this.dataTexto = dataTexto;
            this.hoje = hoje;
        }

        public LocalDate getData() { return data; }
        public String getNome() { return nome; }
        public String getDataTexto() { return dataTexto; }
        public boolean isHoje() { return hoje; }
        public List<Bloco> getBlocos() { return blocos; }
        public Integer getAgoraTopo() { return agoraTopo; }
        void setAgoraTopo(Integer v) { this.agoraTopo = v; }
    }

    private final List<Dia> dias;
    private final int horaInicio;
    private final int horaFim;

    GrelhaHorario(List<Dia> dias, int horaInicio, int horaFim) {
        this.dias = dias;
        this.horaInicio = horaInicio;
        this.horaFim = horaFim;
    }

    public List<Dia> getDias() { return dias; }
    public int getHoraInicio() { return horaInicio; }
    public int getHoraFim() { return horaFim; }
    public int getAlturaPx() { return (horaFim - horaInicio) * PX_POR_HORA; }

    /** Horas para a coluna da esquerda: 7, 8, ... */
    public List<Integer> getHoras() {
        List<Integer> horas = new ArrayList<>();
        for (int h = horaInicio; h < horaFim; h++) {
            horas.add(h);
        }
        return horas;
    }

    public boolean isVazia() {
        return dias.stream().allMatch(d -> d.getBlocos().isEmpty());
    }
}
