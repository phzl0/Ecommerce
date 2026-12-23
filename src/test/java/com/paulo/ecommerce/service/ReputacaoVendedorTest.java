package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Termômetro do vendedor: faixas fixas pela proporção de problemas, a partir de 5 pedidos concluídos. */
class ReputacaoVendedorTest {
  @Test
  void bandsFollowTheProblemRate() {
    assertEquals(0, ReputacaoVendedorService.nivel(4, 0));
    assertEquals(5, ReputacaoVendedorService.nivel(100, 2));
    assertEquals(4, ReputacaoVendedorService.nivel(100, 4));
    assertEquals(3, ReputacaoVendedorService.nivel(100, 7));
    assertEquals(2, ReputacaoVendedorService.nivel(100, 10));
    assertEquals(1, ReputacaoVendedorService.nivel(100, 11));
    assertEquals("Sem reputação ainda", ReputacaoVendedorService.rotulo(0));
    assertEquals(0, new java.math.BigDecimal("12.35").compareTo(VendedorFinanceiroService.comissao(new java.math.BigDecimal("123.45"), new java.math.BigDecimal("10"))));
  }
}
