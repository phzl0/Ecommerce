package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class NomeNaFaturaTest {
  @Test
  void defaultsAndNormalizes() {
    assertEquals("LEVEL", PagamentoService.nomeNaFatura("LEVEL"));
    assertEquals("LEVEL COMMERCE", PagamentoService.nomeNaFatura("  level commerce "));
    assertEquals("LEVEL-STORE.BR", PagamentoService.nomeNaFatura("Level-Store.br"));
  }

  @Test
  void rejectsWhatCardNetworksWouldCutOrRefuse() {
    for (String invalido : new String[] {"", "   ", null, "LOJA ÇÃO", "NOME-MUITO-LONGO-PARA-A-FATURA", "-LEVEL", "LEVEL*"})
      assertThrows(IllegalStateException.class, () -> PagamentoService.nomeNaFatura(invalido), String.valueOf(invalido));
  }
}
