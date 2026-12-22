package com.paulo.ecommerce.service;

/** CNPJ: só dígitos, 14 números e os dois dígitos verificadores certos. Sem consulta externa. */
public final class Cnpj {
  private Cnpj() {}

  public static String limpar(String valor) {
    return valor == null ? "" : valor.replaceAll("\\D", "");
  }

  public static boolean valido(String valor) {
    String d = limpar(valor);
    if (d.length() != 14 || d.chars().distinct().count() == 1) return false;
    return digito(d, 12) == d.charAt(12) - '0' && digito(d, 13) == d.charAt(13) - '0';
  }

  private static int digito(String d, int tamanho) {
    int soma = 0;
    int peso = tamanho - 7;
    for (int i = 0; i < tamanho; i++) {
      soma += (d.charAt(i) - '0') * peso;
      peso = peso == 2 ? 9 : peso - 1;
    }
    int resto = soma % 11;
    return resto < 2 ? 0 : 11 - resto;
  }

  /** "12.345.678/0001-95" para mostrar ao próprio vendedor e ao admin. */
  public static String formatar(String valor) {
    String d = limpar(valor);
    if (d.length() != 14) return d;
    return d.substring(0, 2) + "." + d.substring(2, 5) + "." + d.substring(5, 8) + "/" + d.substring(8, 12) + "-" + d.substring(12);
  }
}
