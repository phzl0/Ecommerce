package com.paulo.ecommerce.model;

import java.util.Arrays;

/**
 * XP de cada nível da temporada (decidido em 21/12/2026): cresce a cada nível (no padrão, o nível 1 pede
 * 5.000 XP, o 15 pede 18.700 e o 30 pede 37.700; total de 600.000). A temporada guarda o XP de cada nível
 * em {@code passe_temporadas.xp_niveis}; sem isso, todo nível pede {@code xp_por_nivel} (temporadas antigas).
 *
 * <p>Nível n liberado = XP total maior ou igual à soma dos níveis 1..n. O nível mostrado é o número de
 * níveis liberados, no mínimo 1 (mesma regra de antes).
 */
public final class CurvaXp {
  /** XP do primeiro nível na curva gerada. */
  public static final int PRIMEIRO_NIVEL = 5_000;
  private static final double EXPOENTE = 1.2;

  private final int[] doNivel;
  private final int[] acumulado;

  private CurvaXp(int[] doNivel) {
    this.doNivel = doNivel;
    this.acumulado = new int[doNivel.length + 1];
    for (int i = 0; i < doNivel.length; i++) acumulado[i + 1] = Math.addExact(acumulado[i], doNivel[i]);
  }

  public static CurvaXp de(PasseTemporada temporada) {
    int niveis = temporada.getTotalNiveis() == null ? 1 : Math.max(1, temporada.getTotalNiveis());
    int[] lidos = ler(temporada.getXpNiveis());
    if (lidos != null && lidos.length == niveis) return new CurvaXp(lidos);
    int passo = temporada.getXpPorNivel() == null ? 1 : Math.max(1, temporada.getXpPorNivel());
    int[] iguais = new int[niveis];
    Arrays.fill(iguais, passo);
    return new CurvaXp(iguais);
  }

  /** Curva crescente com a soma exata de {@code total} (arredondada a centenas; a sobra vai para o último nível). */
  public static String gerar(int niveis, int total) {
    if (niveis < 1 || total < niveis) throw new IllegalArgumentException("Curva de XP inválida.");
    int base = Math.min(PRIMEIRO_NIVEL, total / niveis);
    double soma = 0;
    for (int k = 0; k < niveis; k++) soma += Math.pow(k, EXPOENTE);
    double fator = soma == 0 ? 0 : (total - (double) base * niveis) / soma;
    int[] xp = new int[niveis];
    long somados = 0;
    for (int k = 0; k < niveis; k++) {
      xp[k] = Math.max(1, (int) Math.round((base + fator * Math.pow(k, EXPOENTE)) / 100.0) * 100);
      somados += xp[k];
    }
    xp[niveis - 1] = (int) Math.max(1, xp[niveis - 1] + (total - somados));
    StringBuilder texto = new StringBuilder();
    for (int v : xp) texto.append(texto.length() == 0 ? "" : ",").append(v);
    return texto.toString();
  }

  private static int[] ler(String texto) {
    if (texto == null || texto.isBlank()) return null;
    try {
      int[] xp = Arrays.stream(texto.split(",")).map(String::strip).mapToInt(Integer::parseInt).toArray();
      return Arrays.stream(xp).allMatch(v -> v > 0) ? xp : null;
    } catch (NumberFormatException e) {
      return null;
    }
  }

  public int niveis() { return doNivel.length; }

  /** XP total para completar o passe. */
  public int total() { return acumulado[doNivel.length]; }

  /** XP total para liberar o nível (soma dos níveis 1..nivel). */
  public int necessario(int nivel) { return acumulado[Math.max(0, Math.min(doNivel.length, nivel))]; }

  /** XP que só o nível pede (o "passo" daquele nível). */
  public int doNivel(int nivel) { return doNivel[Math.max(1, Math.min(doNivel.length, nivel)) - 1]; }

  /** Quantos níveis o XP total já liberou (0 a niveis). */
  public int liberados(int xpTotal) {
    int n = 0;
    while (n < doNivel.length && xpTotal >= acumulado[n + 1]) n++;
    return n;
  }

  /** Nível mostrado: os liberados, no mínimo 1. */
  public int nivelAtual(int xpTotal) { return Math.max(1, liberados(xpTotal)); }

  public boolean completo(int xpTotal) { return xpTotal >= total(); }

  /** XP do passo em andamento (o próximo nível a liberar; no fim, o último). */
  public int passoAtual(int xpTotal) { return doNivel(Math.min(doNivel.length, liberados(xpTotal) + 1)); }

  /** XP já feito dentro do passo em andamento (no fim, o passo cheio). */
  public int noPasso(int xpTotal) {
    if (completo(xpTotal)) return doNivel(doNivel.length);
    return Math.max(0, xpTotal - acumulado[liberados(xpTotal)]);
  }

  /** Quanto falta para o próximo nível (0 no fim). */
  public int faltam(int xpTotal) { return completo(xpTotal) ? 0 : passoAtual(xpTotal) - noPasso(xpTotal); }
}
