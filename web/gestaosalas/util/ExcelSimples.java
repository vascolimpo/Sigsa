package com.uem.gestaosalas.util;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Gera um ficheiro .xlsx simples (uma folha: titulo, linha de informacao, cabecalho e dados)
 * sem bibliotecas externas: um .xlsx e um ZIP com ficheiros XML. Todo o texto vai como texto
 * (nunca como formula), por isso um valor que comece por "=" nao e executado pelo Excel.
 */
public final class ExcelSimples {

    private ExcelSimples() {
    }

    public static byte[] gerar(String nomeFolha, String titulo, String info,
                               List<String> cabecalhos, List<List<String>> linhas) throws IOException {
        String folha = nomeDaFolha(nomeFolha);
        int colunas = cabecalhos.size();
        int ultimaLinha = 3 + linhas.size();
        String ultimaColuna = letraDaColuna(Math.max(colunas, 1) - 1);

        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(saida, StandardCharsets.UTF_8)) {
            ficheiro(zip, "[Content_Types].xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                    + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                    + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                    + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                    + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                    + "<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>"
                    + "</Types>");
            ficheiro(zip, "_rels/.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                    + "</Relationships>");
            ficheiro(zip, "xl/workbook.xml",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" "
                    + "xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                    + "<sheets><sheet name=\"" + xml(folha) + "\" sheetId=\"1\" r:id=\"rId1\"/></sheets>"
                    + "<definedNames><definedName name=\"_xlnm._FilterDatabase\" localSheetId=\"0\" hidden=\"1\">'"
                    + xml(folha.replace("'", "''")) + "'!$A$3:$" + ultimaColuna + "$" + ultimaLinha + "</definedName></definedNames>"
                    + "</workbook>");
            ficheiro(zip, "xl/_rels/workbook.xml.rels",
                    "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                    + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                    + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                    + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>"
                    + "</Relationships>");
            ficheiro(zip, "xl/styles.xml", estilos());
            ficheiro(zip, "xl/worksheets/sheet1.xml",
                    folhaXml(titulo, info, cabecalhos, linhas, colunas, ultimaLinha, ultimaColuna));
        }
        return saida.toByteArray();
    }

    // ---------------------------------------------------------------

    private static String estilos() {
        // fontes: 0 normal, 1 negrito branco (cabecalho), 2 titulo, 3 cinzento italico
        // estilos de celula: 0 normal, 1 cabecalho (fundo verde UEM), 2 titulo, 3 informacao, 4 dados com borda
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<fonts count=\"4\">"
                + "<font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"14\"/><name val=\"Calibri\"/></font>"
                + "<font><i/><sz val=\"10\"/><color rgb=\"FF6B7A72\"/><name val=\"Calibri\"/></font>"
                + "</fonts>"
                + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill>"
                + "<fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF026F0E\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
                + "<borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border>"
                + "<border><left/><right/><top/><bottom style=\"thin\"><color rgb=\"FFDDE3DF\"/></bottom><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"6\">"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>"
                + "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment vertical=\"center\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
                + "<xf numFmtId=\"0\" fontId=\"3\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\"/>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf>"
                + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"left\" vertical=\"top\"/></xf>"
                + "</cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                + "</styleSheet>";
    }

    private static String folhaXml(String titulo, String info, List<String> cabecalhos, List<List<String>> linhas,
                                   int colunas, int ultimaLinha, String ultimaColuna) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
          .append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
          .append("<sheetViews><sheetView workbookViewId=\"0\" showGridLines=\"0\">")
          .append("<pane ySplit=\"3\" topLeftCell=\"A4\" activePane=\"bottomLeft\" state=\"frozen\"/>")
          .append("<selection pane=\"bottomLeft\" activeCell=\"A4\" sqref=\"A4\"/></sheetView></sheetViews>")
          .append("<sheetFormatPr defaultRowHeight=\"15\"/>");

        // larguras: o maior texto de cada coluna (limitado)
        sb.append("<cols>");
        for (int c = 0; c < colunas; c++) {
            int maior = tamanho(cabecalhos.get(c));
            for (List<String> linha : linhas) {
                if (c < linha.size()) {
                    maior = Math.max(maior, tamanho(linha.get(c)));
                }
            }
            double largura = Math.min(60, Math.max(10, maior + 3));
            sb.append("<col min=\"").append(c + 1).append("\" max=\"").append(c + 1)
              .append("\" width=\"").append(largura).append("\" customWidth=\"1\"/>");
        }
        sb.append("</cols><sheetData>");

        sb.append("<row r=\"1\" ht=\"22\" customHeight=\"1\">").append(texto("A1", titulo, 2)).append("</row>");
        sb.append("<row r=\"2\">").append(texto("A2", info, 3)).append("</row>");
        sb.append("<row r=\"3\" ht=\"20\" customHeight=\"1\">");
        for (int c = 0; c < colunas; c++) {
            sb.append(texto(letraDaColuna(c) + "3", cabecalhos.get(c), 1));
        }
        sb.append("</row>");

        int r = 4;
        for (List<String> linha : linhas) {
            sb.append("<row r=\"").append(r).append("\">");
            for (int c = 0; c < colunas; c++) {
                String valor = c < linha.size() && linha.get(c) != null ? linha.get(c) : "";
                String ref = letraDaColuna(c) + r;
                if (ehInteiroSimples(valor)) {
                    sb.append("<c r=\"").append(ref).append("\" s=\"5\"><v>").append(valor).append("</v></c>");
                } else {
                    sb.append(texto(ref, valor, 4));
                }
            }
            sb.append("</row>");
            r++;
        }
        sb.append("</sheetData>");
        sb.append("<autoFilter ref=\"A3:").append(ultimaColuna).append(ultimaLinha).append("\"/>");
        sb.append("<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/>");
        sb.append("<pageSetup orientation=\"landscape\" paperSize=\"9\" fitToHeight=\"0\"/>");
        sb.append("</worksheet>");
        return sb.toString();
    }

    private static String texto(String ref, String valor, int estilo) {
        return "<c r=\"" + ref + "\" s=\"" + estilo + "\" t=\"inlineStr\"><is><t xml:space=\"preserve\">"
                + xml(valor == null ? "" : valor) + "</t></is></c>";
    }

    /** Inteiros curtos sem zeros a esquerda ficam como numero (ordenam bem); o resto fica como texto. */
    private static boolean ehInteiroSimples(String valor) {
        return valor.matches("-?[1-9][0-9]{0,8}|0");
    }

    private static int tamanho(String s) {
        return s == null ? 0 : Math.min(s.length(), 60);
    }

    static String letraDaColuna(int indice) {
        StringBuilder sb = new StringBuilder();
        int n = indice;
        do {
            sb.insert(0, (char) ('A' + n % 26));
            n = n / 26 - 1;
        } while (n >= 0);
        return sb.toString();
    }

    private static String nomeDaFolha(String nome) {
        String limpo = (nome == null ? "" : nome).replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        if (limpo.isEmpty()) {
            limpo = "Dados";
        }
        return limpo.length() > 31 ? limpo.substring(0, 31).trim() : limpo;
    }

    /** Escapa o texto para XML e remove caracteres de controlo que o XML nao admite. */
    private static String xml(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '&') sb.append("&amp;");
            else if (ch == '<') sb.append("&lt;");
            else if (ch == '>') sb.append("&gt;");
            else if (ch == '"') sb.append("&quot;");
            else if (ch == '\t' || ch == '\n' || ch == '\r' || (ch >= 0x20 && ch != 0xFFFE && ch != 0xFFFF
                    && !(ch >= 0xD800 && ch <= 0xDFFF))) sb.append(ch);
            else if (Character.isHighSurrogate(ch) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                sb.append(ch).append(s.charAt(++i));
            }
        }
        return sb.toString();
    }

    private static void ficheiro(ZipOutputStream zip, String nome, String conteudo) throws IOException {
        zip.putNextEntry(new ZipEntry(nome));
        zip.write(conteudo.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
