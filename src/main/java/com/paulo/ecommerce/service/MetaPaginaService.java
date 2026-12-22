package com.paulo.ecommerce.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.ProdutoRepository;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

/**
 * Título, descrição, prévia de compartilhamento (Open Graph) e dados estruturados de cada página da loja.
 * A vitrine é montada no navegador; sem isto, Google e WhatsApp veriam só "LEVEL COMMERCE" em todas as páginas.
 */
@Service
public class MetaPaginaService {
  public static final String MARCA = "LEVEL COMMERCE";
  static final String DESCRICAO_LOJA = "Periféricos, tecnologia e códigos digitais com Pix, cartão em até 12x e devolução grátis em 7 dias.";
  /** Páginas da conta e da compra: não entram no Google. */
  private static final List<String> PRIVADAS = List.of("/sacola", "/conta", "/checkout", "/login", "/cadastro", "/recuperar-senha",
      "/redefinir-senha", "/confirmar-email", "/confirmar-troca-email", "/pagamento", "/pedidos", "/perfil", "/jogador");

  public record Meta(String titulo, String descricao, String imagem, String canonical, String tipo, String jsonLd, boolean indexar, boolean existe) {}
  public record Url(String endereco, java.time.LocalDateTime alterado) {}

  private final ProdutoRepository produtos;
  private final ProdutoService produtoService;
  private final CategoriaService categorias;
  private final AvaliacaoService avaliacoes;
  private final ObjectMapper json;
  private final String base;

  public MetaPaginaService(ProdutoRepository produtos, ProdutoService produtoService, CategoriaService categorias,
      AvaliacaoService avaliacoes, ObjectMapper json, @Value("${app.url:http://localhost:8080}") String base) {
    this.produtos = produtos;
    this.produtoService = produtoService;
    this.categorias = categorias;
    this.avaliacoes = avaliacoes;
    this.json = json;
    this.base = base.replaceAll("/+$", "");
  }

  public String base() { return base; }

  @Transactional(readOnly = true)
  public Meta para(String caminho, Long categoriaId) {
    if (caminho.startsWith("/produto/")) return produto(caminho.substring("/produto/".length()));
    boolean privada = PRIVADAS.stream().anyMatch(p -> caminho.equals(p) || caminho.startsWith(p + "/"));
    String imagem = base + "/app/compartilhar.png";
    // Perfil de jogador: prévia de link sem o nome da pessoa e sem indexação.
    if (caminho.startsWith("/jogador/"))
      return new Meta("Perfil de jogador | " + MARCA, "Conquistas, molduras e selos no Passe LEVEL.", imagem, null, "profile", null, false, true);
    return switch (caminho) {
      case "/" -> new Meta(MARCA + " | Tecnologia e periféricos com Pix e 12x", DESCRICAO_LOJA, imagem, base + "/", "website", loja(), true, true);
      case "/catalogo" -> catalogo(categoriaId, imagem);
      case "/ofertas" -> new Meta("Ofertas | " + MARCA, "Descontos no Pix e cupons da LEVEL COMMERCE.", imagem, base + "/ofertas", "website", null, true, true);
      case "/ajuda" -> new Meta("Central de ajuda | " + MARCA, "Pedidos, entregas, trocas, devoluções e reembolsos na LEVEL COMMERCE.", imagem, base + "/ajuda", "website", null, true, true);
      case "/comparar" -> new Meta("Comparar produtos | " + MARCA, DESCRICAO_LOJA, imagem, null, "website", null, false, true);
      case "/passe", "/passe/missoes" -> new Meta("PassLevel | " + MARCA, "Compre, cumpra missões e ganhe recompensas no PassLevel.", imagem, base + caminho, "website", null, true, true);
      case "/passe/premium" -> new Meta("Gratuito ou Premium | " + MARCA, "Compare as trilhas do PassLevel: prêmios, missões e XP de cada uma.", imagem, base + caminho, "website", null, true, true);
      case "/passe/historico" -> new Meta("Histórico de XP | " + MARCA, DESCRICAO_LOJA, imagem, null, "website", null, false, true);
      case "/eventos" -> new Meta("Eventos | " + MARCA, "Eventos da LEVEL COMMERCE: XP extra nas compras e selos para a sua coleção.", imagem, base + caminho, "website", null, true, true);
      default -> new Meta(MARCA, DESCRICAO_LOJA, imagem, null, "website", null, !privada, true);
    };
  }

  private Meta catalogo(Long categoriaId, String imagem) {
    if (categoriaId != null) {
      var categoria = categorias.listarTodas().stream().filter(c -> c.getId().equals(categoriaId)).findFirst();
      if (categoria.isPresent()) {
        String desc = texto(categoria.get().getDescricao(), "Produtos de " + categoria.get().getNome() + " na LEVEL COMMERCE, com Pix e cartão em até 12x.");
        return new Meta(categoria.get().getNome() + " | " + MARCA, desc, imagem, base + "/catalogo?categoriaId=" + categoriaId, "website", null, true, true);
      }
    }
    return new Meta("Catálogo | " + MARCA, "Todos os produtos da LEVEL COMMERCE.", imagem, base + "/catalogo", "website", null, true, true);
  }

  private Meta produto(String idTexto) {
    Produto p = null;
    try { p = produtos.findById(Long.parseLong(idTexto)).filter(produtoService::disponivelNaLoja).orElse(null); }
    catch (NumberFormatException ignorado) { /* endereço inválido: página não encontrada */ }
    if (p == null) return new Meta("Produto não encontrado | " + MARCA, DESCRICAO_LOJA, base + "/app/compartilhar.png", null, "website", null, false, false);
    Produto raiz = p.getProdutoPrincipalId() == null ? p : produtos.findById(p.getProdutoPrincipalId()).orElse(p);
    String nome = p.getProdutoPrincipalId() == null || p.opcao().isBlank() ? raiz.getNome() : raiz.getNome() + " · " + p.opcao();
    String descricao = texto(p.getDescricaoCurta(), texto(raiz.getDescricaoCurta(), texto(p.getDescricao(), texto(raiz.getDescricao(), DESCRICAO_LOJA))));
    var fotos = (p.imagens().isEmpty() ? raiz.imagens() : p.imagens()).stream().map(this::absoluta).toList();
    String url = base + "/produto/" + p.getId();
    var resumo = avaliacoes.resumoPorFamilia(List.of(raiz.getId())).getOrDefault(raiz.getId(), new AvaliacaoService.Resumo(0, 0));

    Map<String, Object> oferta = new LinkedHashMap<>();
    oferta.put("@type", "Offer");
    oferta.put("url", url);
    oferta.put("priceCurrency", "BRL");
    oferta.put("price", p.getPreco().setScale(2, RoundingMode.HALF_UP).toPlainString());
    oferta.put("availability", p.getEstoque() != null && p.getEstoque() > 0 ? "https://schema.org/InStock" : "https://schema.org/OutOfStock");
    oferta.put("itemCondition", "https://schema.org/NewCondition");
    oferta.put("seller", Map.of("@type", "Organization", "name", MARCA));
    Map<String, Object> dados = new LinkedHashMap<>();
    dados.put("@context", "https://schema.org");
    dados.put("@type", "Product");
    dados.put("name", nome);
    dados.put("description", descricao);
    if (!fotos.isEmpty()) dados.put("image", fotos);
    if (p.getSku() != null) dados.put("sku", p.getSku());
    String marca = p.getMarca() != null ? p.getMarca() : raiz.getMarca();
    if (marca != null && !marca.isBlank()) dados.put("brand", Map.of("@type", "Brand", "name", marca));
    if (raiz.getCategoria() != null) dados.put("category", raiz.getCategoria().getNome());
    dados.put("offers", oferta);
    if (resumo.total() > 0) dados.put("aggregateRating", Map.of("@type", "AggregateRating",
        "ratingValue", String.format(java.util.Locale.ROOT, "%.1f", resumo.media()), "reviewCount", resumo.total()));
    List<Object> grafo = new ArrayList<>(List.of(dados));
    if (raiz.getCategoria() != null) grafo.add(Map.of("@context", "https://schema.org", "@type", "BreadcrumbList", "itemListElement", List.of(
        Map.of("@type", "ListItem", "position", 1, "name", "Início", "item", base + "/"),
        Map.of("@type", "ListItem", "position", 2, "name", raiz.getCategoria().getNome(), "item", base + "/catalogo?categoriaId=" + raiz.getCategoria().getId()),
        Map.of("@type", "ListItem", "position", 3, "name", nome))));
    String preco = "R$ " + String.format(new java.util.Locale("pt", "BR"), "%,.2f", p.getPreco());
    return new Meta(nome + " | " + MARCA, corta(preco + " · " + descricao, 300), fotos.isEmpty() ? base + "/app/compartilhar.png" : fotos.get(0),
        url, "product", escrever(grafo.size() == 1 ? dados : grafo), true, true);
  }

  private String loja() {
    return escrever(List.of(
        Map.of("@context", "https://schema.org", "@type", "Organization", "name", MARCA, "url", base + "/", "logo", base + "/app/compartilhar.png"),
        Map.of("@context", "https://schema.org", "@type", "WebSite", "name", MARCA, "url", base + "/", "potentialAction", Map.of(
            "@type", "SearchAction", "target", base + "/catalogo?busca={search_term_string}", "query-input", "required name=search_term_string"))));
  }

  /** Endereços públicos para o sitemap.xml: páginas fixas, categorias e produtos à venda (sem variações). */
  @Transactional(readOnly = true)
  public List<Url> enderecos() {
    var lista = new ArrayList<Url>();
    for (String p : List.of("/", "/catalogo", "/ofertas", "/ajuda", "/termos", "/privacidade", "/regulamento")) lista.add(new Url(base + p, null));
    categorias.listarTodas().forEach(c -> lista.add(new Url(base + "/catalogo?categoriaId=" + c.getId(), null)));
    produtos.findAll().stream().filter(p -> p.getProdutoPrincipalId() == null && p.publicado())
        .sorted(java.util.Comparator.comparing(Produto::getId))
        .forEach(p -> lista.add(new Url(base + "/produto/" + p.getId(), p.getAtualizadoEm() != null ? p.getAtualizadoEm() : p.getCriadoEm())));
    return lista;
  }

  /** Cabeçalho HTML com as marcas desta página, já com os textos escapados. */
  public String cabecalho(Meta m) {
    var h = new StringBuilder();
    h.append("<title>").append(HtmlUtils.htmlEscape(m.titulo(), "UTF-8")).append("</title>\n");
    meta(h, "name", "description", m.descricao());
    if (!m.indexar()) meta(h, "name", "robots", "noindex, nofollow");
    if (m.canonical() != null) h.append("    <link rel=\"canonical\" href=\"").append(HtmlUtils.htmlEscape(m.canonical(), "UTF-8")).append("\">\n");
    meta(h, "property", "og:site_name", MARCA);
    meta(h, "property", "og:locale", "pt_BR");
    meta(h, "property", "og:type", m.tipo());
    meta(h, "property", "og:title", m.titulo());
    meta(h, "property", "og:description", m.descricao());
    if (m.canonical() != null) meta(h, "property", "og:url", m.canonical());
    if (m.imagem() != null) meta(h, "property", "og:image", m.imagem());
    meta(h, "name", "twitter:card", "summary_large_image");
    // JSON-LD é dado, não script: o navegador não executa e a CSP (script-src 'self') não bloqueia.
    if (m.jsonLd() != null) h.append("    <script type=\"application/ld+json\">").append(m.jsonLd()).append("</script>\n");
    return h.toString();
  }

  private static void meta(StringBuilder h, String atributo, String nome, String valor) {
    h.append("    <meta ").append(atributo).append("=\"").append(nome).append("\" content=\"").append(HtmlUtils.htmlEscape(valor, "UTF-8")).append("\">\n");
  }

  private String escrever(Object dados) {
    try { return json.writeValueAsString(dados).replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026"); }
    catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
  }

  private String absoluta(String url) {
    return url.startsWith("http://") || url.startsWith("https://") ? url : base + (url.startsWith("/") ? "" : "/") + url;
  }

  private static String texto(String valor, String padrao) {
    return valor == null || valor.isBlank() ? padrao : corta(valor.replaceAll("\\s+", " ").strip(), 300);
  }

  private static String corta(String valor, int max) {
    return valor.length() <= max ? valor : valor.substring(0, max - 1).strip() + "…";
  }
}
