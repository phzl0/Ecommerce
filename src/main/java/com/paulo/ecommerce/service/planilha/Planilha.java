package com.paulo.ecommerce.service.planilha;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Lê e escreve planilhas simples (primeira aba do .xlsx, ou CSV com ";" ou ","), sem biblioteca externa.
 * Cada linha vira um mapa "coluna normalizada → texto". Limites contra arquivo malicioso: tamanho
 * descompactado, número de linhas e XML sem DTD nem entidades externas.
 */
public final class Planilha {

  public static final int MAX_LINHAS = 1000;
  private static final long MAX_DESCOMPACTADO = 20L * 1024 * 1024;
  private static final int MAX_ENTRADAS = 200;

  /** Uma linha de dados; {@code numero} é a linha na planilha (o cabeçalho é a 1). */
  public record Linha(int numero, Map<String, String> valores) implements java.io.Serializable {
    public String get(String coluna) {
      String v = valores.get(coluna);
      return v == null || v.isBlank() ? null : v.strip();
    }
  }

  private Planilha() {}

  public static List<Linha> ler(String nomeArquivo, byte[] conteudo) throws IOException {
    String nome = nomeArquivo == null ? "" : nomeArquivo.toLowerCase(Locale.ROOT);
    boolean zip = conteudo.length > 3 && conteudo[0] == 'P' && conteudo[1] == 'K';
    if (nome.endsWith(".xlsx") || zip) {
      if (!zip) throw new IllegalArgumentException("O arquivo .xlsx está corrompido.");
      return linhas(lerXlsx(conteudo));
    }
    if (nome.endsWith(".xls")) throw new IllegalArgumentException("Formato .xls antigo: salve como .xlsx ou CSV.");
    return linhas(lerCsv(texto(conteudo)));
  }

  /** Nome de coluna comparável: minúsculas, sem acento, espaços e hífens viram "_". */
  public static String coluna(String nome) {
    String sem = Normalizer.normalize(nome == null ? "" : nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return sem.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s\\-]+", "_").replaceAll("[^a-z0-9_]", "");
  }

  /**
   * Número em formato brasileiro ou internacional: "1.299,90", "1299,90", "1299.90", "R$ 15". Um ponto
   * só é decimal; ponto e vírgula juntos, vale o último como decimal. Texto inválido lança erro.
   */
  public static BigDecimal numero(String texto) {
    if (texto == null || texto.isBlank()) return null;
    String t = texto.replace("R$", "").replace(" ", "").replace(" ", "").strip();
    int virgula = t.lastIndexOf(','), ponto = t.lastIndexOf('.');
    if (virgula >= 0 && ponto >= 0) {
      t = virgula > ponto ? t.replace(".", "").replace(',', '.') : t.replace(",", "");
    } else if (virgula >= 0) {
      t = t.replace(',', '.');
    } else if (t.indexOf('.') != ponto) {
      t = t.replace(".", "");
    }
    try {
      return new BigDecimal(t);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("número inválido: " + texto.strip());
    }
  }

  private static List<Linha> linhas(List<List<String>> tabela) {
    if (tabela.isEmpty()) throw new IllegalArgumentException("A planilha está vazia.");
    List<String> cabecalho = tabela.get(0).stream().map(Planilha::coluna).toList();
    if (cabecalho.stream().allMatch(String::isEmpty)) throw new IllegalArgumentException("A primeira linha precisa ter os nomes das colunas.");
    List<Linha> linhas = new ArrayList<>();
    for (int i = 1; i < tabela.size(); i++) {
      List<String> celulas = tabela.get(i);
      if (celulas.stream().allMatch(c -> c == null || c.isBlank())) continue;
      if (linhas.size() >= MAX_LINHAS) throw new IllegalArgumentException("Envie até " + MAX_LINHAS + " produtos por planilha.");
      Map<String, String> valores = new LinkedHashMap<>();
      for (int c = 0; c < cabecalho.size(); c++) {
        if (cabecalho.get(c).isEmpty()) continue;
        valores.put(cabecalho.get(c), c < celulas.size() ? celulas.get(c) : null);
      }
      linhas.add(new Linha(i + 1, valores));
    }
    return linhas;
  }

  // ── CSV ──────────────────────────────────────────────────────────────────

  /** UTF-8 (com ou sem BOM); se não for UTF-8 válido, Windows-1252 (o "CSV" do Excel em português). */
  private static String texto(byte[] bytes) {
    int inicio = bytes.length >= 3 && (bytes[0] & 0xff) == 0xEF && (bytes[1] & 0xff) == 0xBB && (bytes[2] & 0xff) == 0xBF ? 3 : 0;
    var buffer = ByteBuffer.wrap(bytes, inicio, bytes.length - inicio);
    try {
      return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT).decode(buffer).toString();
    } catch (CharacterCodingException e) {
      return new String(bytes, inicio, bytes.length - inicio, Charset.forName("windows-1252"));
    }
  }

  static List<List<String>> lerCsv(String texto) {
    int fimPrimeira = texto.indexOf('\n');
    String primeira = fimPrimeira < 0 ? texto : texto.substring(0, fimPrimeira);
    char sep = primeira.chars().filter(c -> c == ';').count() >= primeira.chars().filter(c -> c == ',').count() ? ';' : ',';
    List<List<String>> tabela = new ArrayList<>();
    List<String> linha = new ArrayList<>();
    StringBuilder celula = new StringBuilder();
    boolean aspas = false;
    for (int i = 0; i < texto.length(); i++) {
      char c = texto.charAt(i);
      if (aspas) {
        if (c == '"' && i + 1 < texto.length() && texto.charAt(i + 1) == '"') { celula.append('"'); i++; }
        else if (c == '"') aspas = false;
        else celula.append(c);
      } else if (c == '"' && celula.isEmpty()) {
        aspas = true;
      } else if (c == sep) {
        linha.add(celula.toString()); celula.setLength(0);
      } else if (c == '\n' || c == '\r') {
        if (c == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') i++;
        linha.add(celula.toString()); celula.setLength(0);
        tabela.add(linha); linha = new ArrayList<>();
        if (tabela.size() > MAX_LINHAS + 1) break;
      } else {
        celula.append(c);
      }
    }
    if (!celula.isEmpty() || !linha.isEmpty()) { linha.add(celula.toString()); tabela.add(linha); }
    return tabela;
  }

  // ── XLSX ─────────────────────────────────────────────────────────────────

  private static List<List<String>> lerXlsx(byte[] conteudo) throws IOException {
    Map<String, byte[]> partes = new HashMap<>();
    long total = 0;
    int entradas = 0;
    try (var zip = new ZipInputStream(new ByteArrayInputStream(conteudo))) {
      ZipEntry entrada;
      while ((entrada = zip.getNextEntry()) != null) {
        if (++entradas > MAX_ENTRADAS) throw new IllegalArgumentException("Arquivo .xlsx inválido.");
        String nome = entrada.getName();
        boolean util = nome.equals("xl/sharedStrings.xml") || nome.equals("xl/workbook.xml")
            || nome.equals("xl/_rels/workbook.xml.rels") || nome.startsWith("xl/worksheets/sheet");
        var saida = new ByteArrayOutputStream();
        byte[] bloco = new byte[8192];
        int lidos;
        while ((lidos = zip.read(bloco)) > 0) {
          total += lidos;
          if (total > MAX_DESCOMPACTADO) throw new IllegalArgumentException("A planilha é grande demais. Envie até " + MAX_LINHAS + " produtos.");
          if (util) saida.write(bloco, 0, lidos);
        }
        if (util) partes.put(nome, saida.toByteArray());
      }
    }
    String aba = primeiraAba(partes);
    if (aba == null || !partes.containsKey(aba)) throw new IllegalArgumentException("Não encontrei nenhuma aba no arquivo .xlsx.");
    List<String> compartilhados = new ArrayList<>();
    if (partes.containsKey("xl/sharedStrings.xml")) {
      NodeList itens = xml(partes.get("xl/sharedStrings.xml")).getElementsByTagNameNS("*", "si");
      for (int i = 0; i < itens.getLength(); i++) compartilhados.add(textoDe((Element) itens.item(i)));
    }
    List<List<String>> tabela = new ArrayList<>();
    NodeList linhas = xml(partes.get(aba)).getElementsByTagNameNS("*", "row");
    for (int i = 0; i < linhas.getLength() && tabela.size() <= MAX_LINHAS + 1; i++) {
      Element linha = (Element) linhas.item(i);
      int numero = inteiro(linha.getAttribute("r"), tabela.size() + 1);
      while (tabela.size() < numero - 1) tabela.add(List.of());
      TreeMap<Integer, String> celulas = new TreeMap<>();
      NodeList cs = linha.getElementsByTagNameNS("*", "c");
      for (int j = 0; j < cs.getLength(); j++) {
        Element c = (Element) cs.item(j);
        int col = c.hasAttribute("r") ? colunaDe(c.getAttribute("r")) : (celulas.isEmpty() ? 0 : celulas.lastKey() + 1);
        if (col > 200) continue;
        celulas.put(col, valor(c, compartilhados));
      }
      List<String> valores = new ArrayList<>();
      for (int col = 0; celulas.ceilingKey(col) != null; col++) valores.add(celulas.getOrDefault(col, ""));
      tabela.add(valores);
    }
    return tabela;
  }

  private static String primeiraAba(Map<String, byte[]> partes) {
    try {
      Element sheet = (Element) xml(partes.get("xl/workbook.xml")).getElementsByTagNameNS("*", "sheet").item(0);
      String rid = sheet.getAttributeNS("http://schemas.openxmlformats.org/officeDocument/2006/relationships", "id");
      NodeList rels = xml(partes.get("xl/_rels/workbook.xml.rels")).getElementsByTagNameNS("*", "Relationship");
      for (int i = 0; i < rels.getLength(); i++) {
        Element rel = (Element) rels.item(i);
        if (rel.getAttribute("Id").equals(rid)) {
          String alvo = rel.getAttribute("Target");
          return alvo.startsWith("/") ? alvo.substring(1) : "xl/" + alvo;
        }
      }
    } catch (RuntimeException | IOException semIndice) {
      // Sem workbook legível: cai na primeira aba pelo nome.
    }
    return partes.keySet().stream().filter(n -> n.matches("xl/worksheets/sheet\\d+\\.xml"))
        .min(java.util.Comparator.comparingInt(n -> Integer.parseInt(n.replaceAll("\\D", "")))).orElse(null);
  }

  private static String valor(Element c, List<String> compartilhados) {
    String tipo = c.getAttribute("t");
    if ("inlineStr".equals(tipo)) return textoDe(c);
    NodeList vs = c.getElementsByTagNameNS("*", "v");
    String v = vs.getLength() == 0 ? "" : vs.item(0).getTextContent();
    if ("s".equals(tipo)) {
      int i = inteiro(v, -1);
      return i >= 0 && i < compartilhados.size() ? compartilhados.get(i) : "";
    }
    if ("b".equals(tipo)) return "1".equals(v) ? "sim" : "não";
    if (tipo.isEmpty() || "n".equals(tipo)) {
      // Número do Excel (ex.: 199.90000000000001): até 6 casas, sem notação científica.
      try { return new BigDecimal(v).setScale(6, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(); }
      catch (NumberFormatException e) { return v; }
    }
    return v;
  }

  private static String textoDe(Element e) {
    var t = new StringBuilder();
    NodeList ts = e.getElementsByTagNameNS("*", "t");
    for (int i = 0; i < ts.getLength(); i++) {
      // Texto fonético (rPh) não faz parte do valor.
      if (!"rPh".equals(ts.item(i).getParentNode().getLocalName())) t.append(ts.item(i).getTextContent());
    }
    return t.toString();
  }

  private static int colunaDe(String referencia) {
    int col = 0;
    for (char ch : referencia.toCharArray()) {
      if (!Character.isLetter(ch)) break;
      col = col * 26 + (Character.toUpperCase(ch) - 'A' + 1);
    }
    return col - 1;
  }

  private static int inteiro(String texto, int padrao) {
    try { return Integer.parseInt(texto.replaceAll("\\D", "")); } catch (NumberFormatException e) { return padrao; }
  }

  private static Document xml(byte[] bytes) throws IOException {
    if (bytes == null) throw new IOException("parte ausente");
    try {
      var f = DocumentBuilderFactory.newInstance();
      f.setNamespaceAware(true);
      f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      f.setFeature("http://xml.org/sax/features/external-general-entities", false);
      f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      f.setXIncludeAware(false);
      f.setExpandEntityReferences(false);
      f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      InputStream in = new ByteArrayInputStream(bytes);
      return f.newDocumentBuilder().parse(in);
    } catch (javax.xml.parsers.ParserConfigurationException | org.xml.sax.SAXException e) {
      throw new IllegalArgumentException("Arquivo .xlsx inválido.");
    }
  }

  // ── Escrita ──────────────────────────────────────────────────────────────

  /** CSV com ";" e BOM, que o Excel em português abre com acentos e colunas certos. */
  public static byte[] csv(List<String> cabecalho, List<List<String>> linhas) {
    var sb = new StringBuilder("﻿");
    for (List<String> linha : concat(cabecalho, linhas)) {
      sb.append(String.join(";", linha.stream().map(Planilha::celulaCsv).toList())).append("\r\n");
    }
    return sb.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static String celulaCsv(String v) {
    String s = v == null ? "" : v;
    // Evita que o Excel trate o texto como fórmula.
    if (!s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0 && !s.matches("-?\\d+([.,]\\d+)?")) s = "'" + s;
    return s.matches(".*[;\"\\r\\n].*") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
  }

  /** .xlsx mínimo com uma aba e todas as células como texto. */
  public static byte[] xlsx(String aba, List<String> cabecalho, List<List<String>> linhas) throws IOException {
    var saida = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(saida)) {
      parte(zip, "[Content_Types].xml", """
          <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
          <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""");
      parte(zip, "_rels/.rels", """
          <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""");
      parte(zip, "xl/workbook.xml", """
          <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
          <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="%s" sheetId="1" r:id="rId1"/></sheets></workbook>""".formatted(escapar(aba)));
      parte(zip, "xl/_rels/workbook.xml.rels", """
          <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
          <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""");
      var sheet = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
          + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
      int r = 1;
      for (List<String> linha : concat(cabecalho, linhas)) {
        sheet.append("<row r=\"").append(r).append("\">");
        for (String v : linha) {
          sheet.append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(escapar(v == null ? "" : v)).append("</t></is></c>");
        }
        sheet.append("</row>");
        r++;
      }
      sheet.append("</sheetData></worksheet>");
      parte(zip, "xl/worksheets/sheet1.xml", sheet.toString());
    }
    return saida.toByteArray();
  }

  private static List<List<String>> concat(List<String> cabecalho, List<List<String>> linhas) {
    var todas = new ArrayList<List<String>>();
    todas.add(cabecalho);
    todas.addAll(linhas);
    return todas;
  }

  private static void parte(ZipOutputStream zip, String nome, String conteudo) throws IOException {
    zip.putNextEntry(new ZipEntry(nome));
    zip.write(conteudo.getBytes(StandardCharsets.UTF_8));
    zip.closeEntry();
  }

  private static String escapar(String v) {
    // XML 1.0 não aceita caracteres de controle (fora tab e quebras).
    return v.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "").replace("&", "&amp;").replace("<", "&lt;")
        .replace(">", "&gt;").replace("\"", "&quot;");
  }
}
