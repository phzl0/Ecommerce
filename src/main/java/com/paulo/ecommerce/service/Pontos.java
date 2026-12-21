package com.paulo.ecommerce.service;

/** XP e pontos VIP com ponto nos milhares ("15.000"), como o pontos() da loja. */
public final class Pontos {
  private Pontos() {}

  public static String formatar(long valor) {
    String s = Long.toString(Math.abs(valor));
    var out = new StringBuilder();
    for (int i = 0; i < s.length(); i++) {
      if (i > 0 && (s.length() - i) % 3 == 0) out.append('.');
      out.append(s.charAt(i));
    }
    return valor < 0 ? "-" + out : out.toString();
  }
}
