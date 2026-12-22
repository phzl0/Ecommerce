package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** O destaque da recompensa vem só do tipo: o mesmo tipo sempre dá o mesmo destaque (regra 7). */
class TrilhaPasseDestaqueTest {
  @Test
  void physicalRewardsAreTheHighlightThenDigitalThenCosmetics() {
    assertEquals("lendario", TrilhaPasse.destaque("Fisico"));
    assertEquals("epico", TrilhaPasse.destaque("Cupom"));
    assertEquals("epico", TrilhaPasse.destaque("Arquivo"));
    assertEquals("raro", TrilhaPasse.destaque("Tema"));
    assertEquals("raro", TrilhaPasse.destaque("Avatar"));
    assertEquals("comum", TrilhaPasse.destaque("Badge"));
    assertEquals("fisico", TrilhaPasse.categoria("Fisico"));
    assertEquals("visual", TrilhaPasse.categoria("Badge"));
    assertEquals("digital", TrilhaPasse.categoria(null));
  }
}
