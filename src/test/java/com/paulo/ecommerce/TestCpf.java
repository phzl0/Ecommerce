package com.paulo.ecommerce;

import com.paulo.ecommerce.model.Usuario;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

/** CPFs válidos e únicos para clientes de teste, que agora precisam deles para comprar. */
public final class TestCpf {
  /** Igual a app.legal.versao em src/test/resources/application.properties. */
  public static final String VERSAO_TERMOS = "teste-1";

  private static final AtomicInteger SEQUENCIA = new AtomicInteger(100_000_001);

  private TestCpf() {}

  public static String novo() {
    String base = String.format("%09d", SEQUENCIA.getAndIncrement());
    String com10 = base + digito(base);
    return com10 + digito(com10);
  }

  /** Marca o usuário como titular completo: CPF válido e maioridade declarada. */
  public static Usuario titular(Usuario usuario) {
    usuario.setCpf(novo());
    usuario.setMaioridadeDeclaradaEm(LocalDateTime.now());
    usuario.aceitarTermos(VERSAO_TERMOS);
    return usuario;
  }

  private static int digito(String d) {
    int soma = 0;
    for (int i = 0; i < d.length(); i++) soma += (d.charAt(i) - '0') * (d.length() + 1 - i);
    int resto = (soma * 10) % 11;
    return resto == 10 ? 0 : resto;
  }
}
