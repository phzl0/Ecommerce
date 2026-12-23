package com.paulo.ecommerce.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * Arquivos da vitrine (static/app) entregues para carregar rápido em aparelho fraco:
 * <ul>
 *   <li>uma versão calculada do conteúdo de todos os arquivos: a página usa endereços
 *       {@code /app/v-<versão>/...}, que o navegador guarda por 1 ano e troca sozinho quando algo muda;</li>
 *   <li>as folhas de estilo da página juntas num arquivo só, na mesma ordem do index.html;</li>
 *   <li>a lista dos módulos JavaScript que a primeira tela importa, para o navegador baixar todos em
 *       paralelo ({@code modulepreload}) em vez de descobrir um por um. Módulos carregados sob demanda
 *       ({@code import("./x.js")}) ficam de fora.</li>
 * </ul>
 */
@Component
public class LojaAssets {
  private static final Pattern FOLHA = Pattern.compile("\\s*<link rel=\"stylesheet\" href=\"/app/([^\"]+)\">");
  private static final Pattern IMPORTACAO = Pattern.compile("(?:from\\s+|import\\s+)\"(\\./[^\"]+|\\.\\./[^\"]+)\"");

  private final String versao;
  private final String estilos;
  private final List<String> modulosIniciais;
  /** Página carregada sob demanda (main.js) por início do endereço; a mais específica vem antes. */
  private static final java.util.LinkedHashMap<String, String> ROTAS = new java.util.LinkedHashMap<>();
  static {
    ROTAS.put("/conta/privacidade", "privacidade.js");
    ROTAS.put("/conta/correio", "");
    ROTAS.put("/conta/favoritos", "");
    ROTAS.put("/produto/", "product.js,vendedor-selo.js");
    ROTAS.put("/catalogo", "catalog.js");
    ROTAS.put("/produtos", "catalog.js");
    ROTAS.put("/ofertas", "ofertas.js");
    ROTAS.put("/ajuda", "ajuda.js");
    ROTAS.put("/sacola", "compra.js");
    ROTAS.put("/checkout", "checkout.js");
    ROTAS.put("/pedidos", "pedidos.js");
    ROTAS.put("/pagamento/retorno", "pedidos.js");
    ROTAS.put("/jogador/", "jogador.js,molduras.js");
    ROTAS.put("/loja/", "loja-vendedor.js,vendedor-selo.js");
    ROTAS.put("/passe/missoes", "missoes.js");
    ROTAS.put("/passe/historico", "passe-historico.js");
    ROTAS.put("/passe", "passe.js");
    ROTAS.put("/eventos", "eventos-pagina.js");
    // Páginas da conta abrem dentro do menu lateral (conta.js): pré-carrega os dois.
    ROTAS.put("/conta/opinioes", "conta-opinioes.js,conta.js");
    ROTAS.put("/conta/perguntas", "conta-opinioes.js,conta.js");
    ROTAS.put("/conta/comunicacoes", "conta-opinioes.js,conta.js");
    ROTAS.put("/conta/reclamacoes", "conta-opinioes.js,conta.js");
    ROTAS.put("/conta/cupons", "conta-cupons.js,conta.js");
    ROTAS.put("/conta/vender", "conta-vender.js,conta.js");
    ROTAS.put("/conta/historico", "conta-cupons.js,conta.js");
    ROTAS.put("/conta/vip", "vip.js,conta.js");
    ROTAS.put("/conta/beneficios", "bau.js,conta.js");
    ROTAS.put("/conta/bau/", "bau.js,conta.js");
    ROTAS.put("/conta/digitais", "colecao.js,conta.js");
    ROTAS.put("/conta", "conta.js");
    ROTAS.put("/perfil", "perfil.js,conta.js,jogador.js,molduras.js");
    ROTAS.put("/confirmar-email", "conta.js");
    ROTAS.put("/confirmar-troca-email", "conta.js");
  }
  private static final String INICIO = "passe-inicio.js";
  private final java.util.Map<String, String> paginas = new java.util.HashMap<>();

  public LojaAssets() throws IOException {
    versao = calcularVersao();
    String index = ler("static/index.html");
    var folhas = new ArrayList<String>();
    Matcher m = FOLHA.matcher(index);
    while (m.find()) folhas.add(m.group(1));
    var css = new StringBuilder();
    for (String folha : folhas) css.append("/* ").append(folha).append(" */\n").append(ler("static/app/" + folha)).append('\n');
    estilos = css.toString();
    modulosIniciais = List.copyOf(modulos("main.js", new LinkedHashSet<>()));
    var entradas = new LinkedHashSet<>(ROTAS.values());
    entradas.add(INICIO);
    for (String entrada : entradas) {
      var extras = new LinkedHashSet<String>();
      for (String modulo : entrada.split(",")) if (!modulo.isEmpty()) modulos(modulo, extras);
      extras.removeAll(modulosIniciais);
      paginas.put(entrada, montarPagina(index, extras));
    }
  }

  /** Prefixo dos endereços versionados, ex.: {@code /app/v-1a2b3c4d5e}. */
  public String prefixo() { return "/app/v-" + versao; }
  public String versao() { return versao; }
  public String estilos() { return estilos; }
  public List<String> modulosIniciais() { return modulosIniciais; }

  /** index.html com endereços versionados, CSS único e pré-carregamento dos módulos da rota pedida. */
  public String pagina(String caminho) {
    // A página inicial mostra o resumo do passe (passe-inicio.js, carregado sob demanda).
    if ("/".equals(caminho)) return paginas.get(INICIO);
    for (var rota : ROTAS.entrySet())
      if (caminho != null && caminho.startsWith(rota.getKey())) return paginas.get(rota.getValue());
    return paginas.get("");
  }

  private String montarPagina(String index, Set<String> extras) {
    String prefixo = prefixo();
    var trocado = FOLHA.matcher(index).replaceAll("");
    var cabeca = new StringBuilder();
    cabeca.append("    <link rel=\"stylesheet\" href=\"").append(prefixo).append("/loja.pacote.css\">\n");
    var todos = new LinkedHashSet<>(modulosIniciais);
    todos.addAll(extras);
    for (String modulo : todos)
      cabeca.append("    <link rel=\"modulepreload\" href=\"").append(prefixo).append('/').append(modulo).append("\">\n");
    trocado = trocado.replace("</head>", cabeca + "</head>");
    return trocado.replace("src=\"/app/", "src=\"" + prefixo + "/").replace("href=\"/app/favicon", "href=\"" + prefixo + "/favicon");
  }

  /** Fecho das importações estáticas a partir de um módulo (caminhos relativos a static/app). */
  private Set<String> modulos(String modulo, Set<String> vistos) throws IOException {
    if (!vistos.add(modulo)) return vistos;
    String codigo = ler("static/app/" + modulo);
    // Ignora import("...") dinâmico: só entram as importações do topo do arquivo.
    Matcher m = IMPORTACAO.matcher(codigo);
    String pasta = modulo.contains("/") ? modulo.substring(0, modulo.lastIndexOf('/') + 1) : "";
    while (m.find()) {
      if (m.start() > 0 && codigo.charAt(m.start() - 1) == '(') continue;
      modulos(normalizar(pasta + m.group(1)), vistos);
    }
    return vistos;
  }

  private static String normalizar(String caminho) {
    var partes = new ArrayList<String>();
    for (String parte : caminho.split("/")) {
      if (parte.isEmpty() || parte.equals(".")) continue;
      if (parte.equals("..")) { if (!partes.isEmpty()) partes.remove(partes.size() - 1); }
      else partes.add(parte);
    }
    return String.join("/", partes);
  }

  private static String calcularVersao() throws IOException {
    try {
      MessageDigest sha = MessageDigest.getInstance("SHA-256");
      Resource[] arquivos = new PathMatchingResourcePatternResolver().getResources("classpath*:static/app/**/*.*");
      Arrays.sort(arquivos, Comparator.comparing(LojaAssets::caminho));
      for (Resource arquivo : arquivos) {
        sha.update(caminho(arquivo).getBytes(StandardCharsets.UTF_8));
        try (InputStream entrada = arquivo.getInputStream()) { sha.update(entrada.readAllBytes()); }
      }
      sha.update(ler("static/index.html").getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(sha.digest()).substring(0, 10);
    } catch (NoSuchAlgorithmException erro) {
      throw new IllegalStateException(erro);
    }
  }

  private static String caminho(Resource arquivo) {
    try {
      String url = arquivo.getURL().toString();
      int i = url.lastIndexOf("static/app/");
      return i < 0 ? url : url.substring(i);
    } catch (IOException erro) {
      return String.valueOf(arquivo.getFilename());
    }
  }

  private static String ler(String caminho) throws IOException {
    try (InputStream entrada = new ClassPathResource(caminho).getInputStream()) {
      return new String(entrada.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
