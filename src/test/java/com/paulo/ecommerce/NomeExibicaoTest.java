package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.service.NomeExibicao;
import org.junit.jupiter.api.Test;

/** Filtro do nome de exibição: barra palavrão, disfarce e nome da loja sem barrar nomes comuns. */
class NomeExibicaoTest {
  @Test
  void acceptsOrdinaryNamesIncludingOnesThatContainShortBadWords() {
    for (String ok : new String[] {"Paulo Gamer", "Cunha", "Computador99", "Desviado", "João_PvP", "Picasso",
        "Deputado X", "Ana.Clara", "Mestre-Jedi", "Disputa", "Rafa 2026"})
      assertEquals(ok, NomeExibicao.validar(ok), ok);
    assertEquals("Paulo Gamer", NomeExibicao.validar("  Paulo   Gamer "));
    assertNull(NomeExibicao.validar("   "));
  }

  @Test
  void refusesProfanityEvenDisguised() {
    for (String ruim : new String[] {"p0rr4", "FodaSe", "merdaaa", "f.o.d.a", "Kar4lho", "c u", "VSF mano", "filho_da_puta",
        "puta", "Pqp", "Arrombado99", "BUCETA", "fuck", "sh1t"})
      assertThrows(IllegalArgumentException.class, () -> NomeExibicao.validar(ruim), ruim);
  }

  @Test
  void refusesStoreNamesAndBadFormats() {
    for (String ruim : new String[] {"Admin", "Suporte Oficial", "LEVEL Commerce", "LevelStaff", "lvl Bot", "ab", "a".repeat(25),
        "<script>", "nome@email", "__", "1234", "-hifen", "dois  espacos!"})
      assertThrows(IllegalArgumentException.class, () -> NomeExibicao.validar(ruim), ruim);
  }
}
