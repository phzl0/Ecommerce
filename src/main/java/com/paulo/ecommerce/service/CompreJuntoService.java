package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compre junto: o produto principal sugere até dois produtos e um desconto sobre eles. O desconto vale
 * para as unidades sugeridas até a quantidade do principal no carrinho, nunca derruba a margem mínima
 * (sem custo conhecido não há desconto) e não se soma ao do Pix: vale o menor preço.
 */
@Service
public class CompreJuntoService {

  public static final int DESCONTO_MAXIMO = 50;

  /** Uma linha de preço: o mesmo produto pode sair em duas linhas (com e sem o desconto do conjunto). */
  public record Linha(Produto produto, int quantidade, BigDecimal precoNormal, BigDecimal precoPix) {
    public BigDecimal total(boolean pix) {
      return (pix ? precoPix : precoNormal).multiply(BigDecimal.valueOf(quantidade));
    }
  }

  public record Item(Produto produto, int quantidade) {}

  public record Sugestao(Produto produto, BigDecimal precoCombo) {}

  private final ProdutoRepository produtos;
  private final ConfiguracaoService configuracoes;

  public CompreJuntoService(ProdutoRepository produtos, ConfiguracaoService configuracoes) {
    this.produtos = produtos;
    this.configuracoes = configuracoes;
  }

  /** Preços de cada item, já com o desconto do conjunto onde ele vale. Ordem estável por id. */
  public List<Linha> precificar(List<Item> itens) {
    Map<Long, Integer> porFamilia = new HashMap<>();
    for (var item : itens) porFamilia.merge(item.produto().raizId(), item.quantidade(), Integer::sum);
    Map<Long, Integer> unidades = new HashMap<>();
    Map<Long, Integer> percentual = new HashMap<>();
    for (var raiz : produtos.findAllById(porFamilia.keySet())) {
      Integer desconto = raiz.getCompreJuntoDesconto();
      if (desconto == null) continue;
      for (Long sugerido : sugeridos(raiz)) {
        unidades.merge(sugerido, porFamilia.get(raiz.getId()), Integer::sum);
        percentual.merge(sugerido, desconto, Math::max);
      }
    }
    List<Linha> linhas = new ArrayList<>();
    for (var item : itens.stream().sorted(Comparator.comparing(i -> i.produto().getId())).toList()) {
      Produto p = item.produto();
      int restante = unidades.getOrDefault(p.raizId(), 0);
      BigDecimal combo = restante > 0 ? precoCombo(p, percentual.get(p.raizId())) : null;
      int comDesconto = combo == null ? 0 : Math.min(item.quantidade(), restante);
      if (comDesconto > 0) {
        unidades.put(p.raizId(), restante - comDesconto);
        linhas.add(new Linha(p, comDesconto, combo, combo.min(p.precoPara(true))));
      }
      if (item.quantidade() > comDesconto)
        linhas.add(new Linha(p, item.quantidade() - comDesconto, p.getPreco(), p.precoPara(true)));
    }
    return linhas;
  }

  /** Preço com o desconto do conjunto, ou null se não houver custo ou se a margem mínima não aguentar. */
  public BigDecimal precoCombo(Produto p, Integer desconto) {
    if (desconto == null || desconto < 1 || desconto > DESCONTO_MAXIMO) return null;
    BigDecimal preco = p.getPreco().multiply(BigDecimal.valueOf(100L - desconto))
        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    BigDecimal minimo = minimo(p);
    return minimo == null || preco.compareTo(minimo) < 0 ? null : preco;
  }

  /** Sugestões que podem ser compradas agora, com o preço do conjunto (vazio se não houver nenhuma). */
  @Transactional(readOnly = true)
  public List<Sugestao> sugestoes(Produto principal, java.util.function.Predicate<Produto> naLoja) {
    Produto raiz = principal.getProdutoPrincipalId() == null ? principal
        : produtos.findById(principal.getProdutoPrincipalId()).orElse(null);
    if (raiz == null || raiz.getCompreJuntoDesconto() == null) return List.of();
    List<Sugestao> lista = new ArrayList<>();
    for (Long id : sugeridos(raiz)) {
      var sugerido = produtos.findById(id).flatMap(s -> compravel(s, naLoja));
      if (sugerido.isEmpty()) continue;
      var preco = precoCombo(sugerido.get(), raiz.getCompreJuntoDesconto());
      if (preco != null) lista.add(new Sugestao(sugerido.get(), preco));
    }
    return lista;
  }

  /** O próprio produto, se tiver estoque, ou a primeira variação publicada com estoque. */
  private java.util.Optional<Produto> compravel(Produto raiz, java.util.function.Predicate<Produto> naLoja) {
    if (naLoja.test(raiz) && raiz.getEstoque() > 0) return java.util.Optional.of(raiz);
    return produtos.findByProdutoPrincipalIdOrderByIdAsc(raiz.getId()).stream()
        .filter(v -> naLoja.test(v) && v.getEstoque() > 0).findFirst();
  }

  /** Grava a escolha do admin. SKUs vazios e desconto vazio desligam o compre junto deste produto. */
  @Transactional
  @CacheEvict(value = {"produto", "produtos"}, allEntries = true)
  public void salvar(Long produtoId, String sku1, String sku2, Integer desconto) {
    Produto principal = produtos.findById(produtoId).orElseThrow(() -> new IllegalArgumentException("Produto inexistente."));
    if (principal.getProdutoPrincipalId() != null)
      throw new IllegalArgumentException("Defina o compre junto no produto principal, não na variação.");
    var escolhidos = new LinkedHashSet<Produto>();
    for (String sku : new String[] {sku1, sku2}) {
      if (sku == null || sku.isBlank()) continue;
      Produto p = produtos.findBySkuIgnoreCase(sku.strip())
          .orElseThrow(() -> new IllegalArgumentException("Não existe produto com o SKU " + sku.strip() + "."));
      Produto raiz = p.getProdutoPrincipalId() == null ? p : produtos.findById(p.getProdutoPrincipalId()).orElseThrow();
      if (Objects.equals(raiz.getId(), principal.getId()))
        throw new IllegalArgumentException("O produto não pode ser sugerido com ele mesmo.");
      escolhidos.add(raiz);
    }
    if (escolhidos.isEmpty() != (desconto == null))
      throw new IllegalArgumentException("Informe ao menos um SKU e o desconto, ou deixe os dois vazios para desligar.");
    if (desconto != null && (desconto < 1 || desconto > DESCONTO_MAXIMO))
      throw new IllegalArgumentException("O desconto do compre junto vai de 1% a " + DESCONTO_MAXIMO + "%.");
    for (Produto p : escolhidos) {
      if (minimo(p) == null)
        throw new IllegalArgumentException("Informe o custo de " + p.getNome() + " para dar desconto sem perder a margem.");
      for (Produto variacao : familiaVendavel(p)) {
        if (precoCombo(variacao, desconto) == null)
          throw new IllegalArgumentException("Com " + desconto + "% de desconto, " + variacao.getNome()
              + " fica abaixo da margem mínima. O maior desconto possível é " + descontoMaximo(variacao) + "%.");
      }
    }
    var lista = new ArrayList<>(escolhidos);
    principal.setCompreJunto1Id(lista.isEmpty() ? null : lista.get(0).getId());
    principal.setCompreJunto2Id(lista.size() < 2 ? null : lista.get(1).getId());
    principal.setCompreJuntoDesconto(desconto);
  }

  /** SKUs gravados, para preencher o formulário do admin. */
  @Transactional(readOnly = true)
  public List<String> skus(Produto principal) {
    return sugeridos(principal).stream().map(id -> produtos.findById(id).map(Produto::getSku).orElse("")).toList();
  }

  private List<Produto> familiaVendavel(Produto raiz) {
    var familia = new ArrayList<Produto>();
    familia.add(raiz);
    familia.addAll(produtos.findByProdutoPrincipalIdOrderByIdAsc(raiz.getId()));
    return familia;
  }

  private int descontoMaximo(Produto p) {
    BigDecimal minimo = minimo(p);
    if (minimo == null || minimo.compareTo(p.getPreco()) >= 0) return 0;
    return BigDecimal.ONE.subtract(minimo.divide(p.getPreco(), 4, RoundingMode.CEILING))
        .multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.FLOOR).intValue();
  }

  /** Menor preço que mantém a margem mínima; a variação sem custo usa o do produto principal. */
  private BigDecimal minimo(Produto p) {
    BigDecimal custo = p.getCusto();
    if (custo == null && p.getProdutoPrincipalId() != null)
      custo = produtos.findById(p.getProdutoPrincipalId()).map(Produto::getCusto).orElse(null);
    if (custo == null) return null;
    int margem = configuracoes.loja().margemMinimaPromocao;
    return custo.multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(100L - margem), 2, RoundingMode.CEILING);
  }

  private static List<Long> sugeridos(Produto raiz) {
    var ids = new ArrayList<Long>();
    if (raiz.getCompreJunto1Id() != null) ids.add(raiz.getCompreJunto1Id());
    if (raiz.getCompreJunto2Id() != null && !raiz.getCompreJunto2Id().equals(raiz.getCompreJunto1Id())) ids.add(raiz.getCompreJunto2Id());
    ids.remove(raiz.getId());
    return ids;
  }
}
