package com.paulo.ecommerce.service;

import com.paulo.ecommerce.repository.ProdutoRepository;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Busca da loja por nome, marca, código, modelo, cor e categoria, sem diferenciar acentos e com
 * sinônimos ({@link SinonimosBusca}). Só quando nada bate exatamente, aceita pequenos erros de digitação. Percorre o catálogo em memória: bom até
 * alguns milhares de produtos; acima disso, trocar por busca textual do PostgreSQL.
 */
@Service
public class BuscaService {
  private final ProdutoRepository produtos;

  public BuscaService(ProdutoRepository produtos) {
    this.produtos = produtos;
  }

  /** {@code ids}: produtos principais, do mais parecido ao menos. {@code aproximada}: precisou corrigir a digitação. */
  public record Resultado(List<Long> ids, boolean aproximada) {}

  private record Ficha(Long id, String nome, List<String> palavras, String texto) {}

  private record Achado(Long id, int pontos, String nome) {}

  @Transactional(readOnly = true)
  public Resultado buscar(String busca) {
    var termos = palavras(busca);
    if (termos.isEmpty()) return new Resultado(List.of(), false);
    var fichas = fichas();
    var exatos = ordenar(fichas, f -> pontosExatos(f, termos));
    if (!exatos.isEmpty()) return new Resultado(exatos, false);
    var parecidos = ordenar(fichas, f -> pontosParecidos(f, termos));
    return new Resultado(parecidos, !parecidos.isEmpty());
  }

  private static List<Long> ordenar(List<Ficha> fichas, java.util.function.ToIntFunction<Ficha> pontuar) {
    return fichas.stream().map(f -> new Achado(f.id(), pontuar.applyAsInt(f), f.nome())).filter(a -> a.pontos() > 0)
        .sorted(Comparator.comparingInt(Achado::pontos).reversed().thenComparing(Achado::nome)).map(Achado::id).toList();
  }

  /** Todo termo precisa aparecer; começo de palavra no nome vale mais. */
  private static int pontosExatos(Ficha f, List<String> termos) {
    int total = 0;
    for (String termo : termos) {
      if (!f.texto().contains(termo)) {
        // Outro nome do mesmo produto vale menos do que a palavra digitada.
        if (SinonimosBusca.de(termo).stream().noneMatch(nome -> f.palavras().stream().anyMatch(p -> p.startsWith(nome)))) return 0;
        total += 1;
        continue;
      }
      boolean noNome = f.nome().contains(termo);
      boolean comeco = f.palavras().stream().anyMatch(p -> p.startsWith(termo));
      total += 1 + (noNome ? 2 : 0) + (comeco ? 2 : 0);
    }
    return total;
  }

  private static int pontosParecidos(Ficha f, List<String> termos) {
    int total = 0;
    for (String termo : termos) {
      int tolerancia = termo.length() < 4 ? 0 : termo.length() < 6 ? 1 : 2;
      int menor = f.texto().contains(termo) ? 0 : Integer.MAX_VALUE;
      for (String palavra : f.palavras()) {
        if (menor == 0) break;
        if (palavra.length() < 3) continue;
        menor = Math.min(menor, distancia(termo, palavra));
        // Ainda digitando: compara com o começo da palavra.
        if (palavra.length() > termo.length()) menor = Math.min(menor, distancia(termo, palavra.substring(0, termo.length())));
      }
      if (menor > tolerancia) return 0;
      total += 4 - menor;
    }
    return total;
  }

  private List<Ficha> fichas() {
    var porRaiz = new LinkedHashMap<Long, List<Object[]>>();
    for (Object[] linha : produtos.textosDeBusca()) porRaiz.computeIfAbsent((Long) linha[0], id -> new ArrayList<>()).add(linha);
    return porRaiz.entrySet().stream().map(e -> {
      var texto = new StringBuilder();
      for (Object[] linha : e.getValue())
        for (int i = 1; i < linha.length; i++) if (linha[i] != null) texto.append(linha[i]).append(' ');
      String normal = normalizar(texto.toString());
      return new Ficha(e.getKey(), normalizar((String) e.getValue().get(0)[1]), List.of(normal.split(" ")), normal);
    }).toList();
  }

  static List<String> palavras(String texto) {
    if (texto == null) return List.of();
    return SinonimosBusca.termos(normalizar(texto.length() > 100 ? texto.substring(0, 100) : texto)).stream().limit(8).toList();
  }

  /** Minúsculas, sem acento, só letras, números e hífen (códigos de produto). */
  static String normalizar(String texto) {
    return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
        .replaceAll("[^\\p{L}\\p{N}-]+", " ").strip();
  }

  /** Letras trocadas, faltando, sobrando ou em ordem invertida contam 1 cada. */
  static int distancia(String a, String b) {
    if (Math.abs(a.length() - b.length()) > 2) return 3;
    int[][] d = new int[a.length() + 1][b.length() + 1];
    for (int i = 0; i <= a.length(); i++) d[i][0] = i;
    for (int j = 0; j <= b.length(); j++) d[0][j] = j;
    for (int i = 1; i <= a.length(); i++)
      for (int j = 1; j <= b.length(); j++) {
        int troca = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + troca);
        if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1))
          d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
      }
    return d[a.length()][b.length()];
  }
}
