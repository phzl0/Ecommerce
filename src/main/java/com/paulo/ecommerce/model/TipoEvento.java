package com.paulo.ecommerce.model;

/**
 * Tipos de evento (22/12/2026). Os quatro primeiros formam o fluxo fixo do mês, um por semana; especiais e
 * sazonais entram quando a loja quiser. Por enquanto todos usam a regra de XP multiplicado em compras; a
 * Missão da Comunidade ganha regras próprias. Corrida XP, Semana de Ofertas e Combo Level ainda serão
 * decididos (nenhum pode ter prêmio por sorte, regra 7 do CLAUDE.md).
 */
public enum TipoEvento {
  CORRIDA_XP("Corrida XP"),
  COMUNIDADE("Missão da Comunidade"),
  OFERTAS("Semana de Ofertas"),
  COMBO("Combo Level"),
  ESPECIAL("Evento especial"),
  SAZONAL("Evento sazonal");

  private final String rotulo;

  TipoEvento(String rotulo) {
    this.rotulo = rotulo;
  }

  public String rotulo() {
    return rotulo;
  }
}
