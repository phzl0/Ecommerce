package com.paulo.ecommerce.service;

import com.paulo.ecommerce.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;

/**
 * Opções de filtro do catálogo com a quantidade de produtos de cada uma. Cada grupo considera os
 * outros filtros escolhidos, menos o dele, para o cliente ver quanto encontra se trocar a opção.
 * As condições são as mesmas de {@link ProdutoRepository#FILTRO}: mudou lá, muda aqui.
 */
@Service
public class FacetasService {
  public record Opcao(String valor, String nome, long total) {}

  public record Facetas(List<Opcao> categorias, List<Opcao> marcas, List<Opcao> cores, List<Opcao> tamanhos,
      List<Opcao> tipos, List<Opcao> notas, long freteGratis, long pix) {}

  /** {@code achados} null = sem busca. {@code gratisAcima} null = loja sem frete grátis. */
  public record Selecao(Collection<Long> achados, Long categoriaId, String marca, String tipo, String cor, String tamanho,
      BigDecimal precoMin, BigDecimal precoMax, boolean pix, boolean freteGratis, BigDecimal gratisAcima, int nota) {}

  /** Um SKU publicado, com os dados do produto principal. */
  private record Sku(Long familia, Long categoriaId, String categoria, String marca, String tipo, String cor, String tamanho,
      BigDecimal preco, boolean pix, boolean fisico) {}

  private final ProdutoRepository produtos;
  private final AvaliacaoService avaliacoes;

  public FacetasService(ProdutoRepository produtos, AvaliacaoService avaliacoes) {
    this.produtos = produtos;
    this.avaliacoes = avaliacoes;
  }

  public Facetas calcular(Selecao s) {
    var agora = LocalDateTime.now();
    var achados = s.achados() == null ? null : new HashSet<>(s.achados());
    var skus = produtos.skusDaLoja().stream().map(l -> sku(l, agora))
        .filter(k -> achados == null || achados.contains(k.familia())).toList();

    Map<Long, BigDecimal> menorPreco = new HashMap<>();
    skus.forEach(k -> menorPreco.merge(k.familia(), k.preco(), BigDecimal::min));
    var notas = avaliacoes.resumoPorFamilia(menorPreco.keySet());
    Predicate<Sku> gratis = k -> k.fisico() && s.gratisAcima() != null && menorPreco.get(k.familia()).compareTo(s.gratisAcima()) >= 0;

    Map<String, Predicate<Sku>> filtros = new LinkedHashMap<>();
    if (s.categoriaId() != null) filtros.put("categoria", k -> s.categoriaId().equals(k.categoriaId()));
    if (!s.marca().isEmpty()) filtros.put("marca", k -> igual(s.marca(), k.marca()));
    if (!s.tipo().isEmpty()) filtros.put("tipo", k -> s.tipo().equals(k.tipo()));
    if (!s.cor().isEmpty()) filtros.put("cor", k -> igual(s.cor(), k.cor()));
    if (!s.tamanho().isEmpty()) filtros.put("tamanho", k -> igual(s.tamanho(), k.tamanho()));
    if (s.precoMin() != null) filtros.put("min", k -> k.preco().compareTo(s.precoMin()) >= 0);
    if (s.precoMax() != null) filtros.put("max", k -> k.preco().compareTo(s.precoMax()) <= 0);
    if (s.pix()) filtros.put("pix", Sku::pix);
    if (s.freteGratis()) filtros.put("gratis", gratis);
    if (s.nota() > 0) filtros.put("nota", k -> nota(notas, k) >= s.nota());

    return new Facetas(
        opcoes(restantes(skus, filtros, "categoria"), k -> k.categoriaId() == null ? null : k.categoriaId().toString(), Sku::categoria),
        opcoes(restantes(skus, filtros, "marca"), k -> chave(k.marca()), Sku::marca),
        opcoes(restantes(skus, filtros, "cor"), k -> chave(k.cor()), Sku::cor),
        opcoes(restantes(skus, filtros, "tamanho"), k -> chave(k.tamanho()), Sku::tamanho),
        opcoes(restantes(skus, filtros, "tipo"), Sku::tipo, k -> "DIGITAL".equals(k.tipo()) ? "Digital" : "Físico"),
        List.of(4, 3, 2).stream().map(n -> new Opcao(n.toString(), n + " estrelas ou mais",
            familias(restantes(skus, filtros, "nota"), k -> nota(notas, k) >= n))).filter(o -> o.total() > 0).toList(),
        familias(restantes(skus, filtros, "gratis"), gratis),
        familias(restantes(skus, filtros, "pix"), Sku::pix));
  }

  private static List<Sku> restantes(List<Sku> skus, Map<String, Predicate<Sku>> filtros, String grupo) {
    return skus.stream().filter(k -> filtros.entrySet().stream()
        .allMatch(f -> f.getKey().equals(grupo) || f.getValue().test(k))).toList();
  }

  private static long familias(List<Sku> skus, Predicate<Sku> condicao) {
    return skus.stream().filter(condicao).map(Sku::familia).distinct().count();
  }

  /** Mais produtos primeiro; empates em ordem alfabética. */
  private static List<Opcao> opcoes(List<Sku> skus, Function<Sku, String> valor, Function<Sku, String> nome) {
    Map<String, Set<Long>> totais = new LinkedHashMap<>();
    Map<String, String> nomes = new HashMap<>();
    for (var k : skus) {
      String v = valor.apply(k);
      if (v == null) continue;
      totais.computeIfAbsent(v, x -> new HashSet<>()).add(k.familia());
      nomes.putIfAbsent(v, nome.apply(k));
    }
    return totais.entrySet().stream().map(e -> new Opcao(e.getKey(), nomes.get(e.getKey()), e.getValue().size()))
        .sorted(Comparator.comparingLong(Opcao::total).reversed().thenComparing(Opcao::nome)).toList();
  }

  private static double nota(Map<Long, AvaliacaoService.Resumo> notas, Sku k) {
    var resumo = notas.get(k.familia());
    return resumo == null ? 0 : resumo.media();
  }

  private static boolean igual(String escolhido, String valor) {
    return Objects.equals(chave(escolhido), chave(valor));
  }

  private static String chave(String texto) {
    return texto == null || texto.isBlank() ? null : texto.toLowerCase(Locale.ROOT);
  }

  private static Sku sku(Object[] l, LocalDateTime agora) {
    var inicio = (LocalDateTime) l[9];
    var fim = (LocalDateTime) l[10];
    boolean pix = l[8] != null && (inicio == null || !inicio.isAfter(agora)) && (fim == null || fim.isAfter(agora));
    return new Sku((Long) l[0], (Long) l[1], (String) l[2], (String) l[3], l[4].toString(), (String) l[5], (String) l[6],
        (BigDecimal) l[7], pix, "FISICO".equals(l[11].toString()));
  }
}
