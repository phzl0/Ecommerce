package com.paulo.ecommerce.service;

/** Validação local de CPF (dígitos verificadores). Não consulta a Receita Federal. */
public final class Cpf {
  private Cpf() {}

  /** Aceita com ou sem pontuação e devolve só os 11 dígitos; recusa CPF inválido. */
  public static String normalizar(String entrada) {
    String digitos = entrada == null ? "" : entrada.replaceAll("[.\\-\\s]", "");
    if (!digitos.matches("[0-9]{11}") || digitos.chars().distinct().count() == 1 || !verificadoresOk(digitos))
      throw new IllegalArgumentException("Informe um CPF válido.");
    return digitos;
  }

  /** Exibição sem expor o número inteiro: ***.456.789-** */
  public static String mascarar(String cpf) {
    if (cpf == null || cpf.length() != 11) return null;
    return "***." + cpf.substring(3, 6) + "." + cpf.substring(6, 9) + "-**";
  }

  private static boolean verificadoresOk(String d) {
    return digito(d, 9) == d.charAt(9) - '0' && digito(d, 10) == d.charAt(10) - '0';
  }

  private static int digito(String d, int tamanho) {
    int soma = 0;
    for (int i = 0; i < tamanho; i++) soma += (d.charAt(i) - '0') * (tamanho + 1 - i);
    int resto = (soma * 10) % 11;
    return resto == 10 ? 0 : resto;
  }
}
