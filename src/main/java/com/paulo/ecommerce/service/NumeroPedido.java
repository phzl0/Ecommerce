package com.paulo.ecommerce.service;

import java.security.SecureRandom;

/**
 * Número curto do pedido (ex.: LC-7K2M9QXD), fácil de ditar no atendimento. Aleatório, para não revelar
 * quantos pedidos a loja tem, e sem caracteres que se confundem (0/O, 1/I/L). O banco garante que é único.
 */
final class NumeroPedido {
  private static final String LETRAS = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
  private static final int TAMANHO = 8;
  private static final SecureRandom SORTEIO = new SecureRandom();

  private NumeroPedido() {}

  static String novo(String prefixo) {
    var numero = new StringBuilder(prefixo).append('-');
    for (int i = 0; i < TAMANHO; i++) numero.append(LETRAS.charAt(SORTEIO.nextInt(LETRAS.length())));
    return numero.toString();
  }
}
