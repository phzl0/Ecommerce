package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.paulo.ecommerce.model.CurvaXp;
import com.paulo.ecommerce.model.PasseTemporada;
import com.paulo.ecommerce.service.PasseService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CurvaXpTest {
  private static PasseTemporada temporada(String curva) {
    var t = new PasseTemporada();
    t.setTotalNiveis(30);
    t.setXpPorNivel(20_000);
    t.setXpNiveis(curva);
    return t;
  }

  @Test
  void curvaPadraoCresceESomaSeiscentosMil() {
    var curva = CurvaXp.de(temporada(CurvaXp.gerar(30, 600_000)));
    assertEquals(600_000, curva.total());
    assertEquals(5_000, curva.doNivel(1));
    assertEquals(18_700, curva.doNivel(15));
    assertEquals(37_700, curva.doNivel(30));
    for (int n = 2; n <= 30; n++) assertTrue(curva.doNivel(n) > curva.doNivel(n - 1), "nível " + n);
  }

  @Test
  void nivelProgressoEFaltam() {
    var curva = CurvaXp.de(temporada(CurvaXp.gerar(30, 600_000)));
    assertEquals(1, curva.nivelAtual(0));
    assertEquals(0, curva.liberados(4_999));
    assertEquals(1, curva.liberados(5_000));
    assertEquals(5_600, curva.passoAtual(5_000));
    assertEquals(1_000, curva.noPasso(6_000));
    assertEquals(4_600, curva.faltam(6_000));
    assertEquals(30, curva.nivelAtual(600_000));
    assertEquals(0, curva.faltam(600_000));
  }

  @Test
  void temporadaSemCurvaUsaOMesmoXpEmTodoNivel() {
    var curva = CurvaXp.de(temporada(null));
    assertEquals(20_000, curva.doNivel(1));
    assertEquals(600_000, curva.total());
    assertEquals(3, curva.liberados(60_000));
  }

  @Test
  void compraRendeCincoMilPorRealSemTeto() {
    assertEquals(395_000, PasseService.xpDaCompra(new BigDecimal("79.00")));
    assertEquals(5_000_000, PasseService.xpDaCompra(new BigDecimal("1000.00")));
  }
}
