package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.RecompensaOpcao;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Etiqueta de raridade: físico sempre; digital só com a escolha do admin no produto, que também dita a raridade. */
class RaridadeEtiquetaTest {
  private static PasseRecompensaNivel premio(String tipo) {
    var r = new PasseRecompensaNivel();
    r.setTipoDigital(tipo);
    return r;
  }

  private static List<RecompensaOpcao> opcao(Produto.Tipo tipo, String raridade, boolean etiqueta) {
    var p = new Produto();
    p.setTipo(tipo);
    p.setRaridade(raridade);
    p.setRaridadeEtiqueta(etiqueta);
    var o = new RecompensaOpcao();
    o.produto = p;
    return List.of(o);
  }

  @Test
  void physicalRewardsAlwaysShowTheLabel() {
    assertTrue(TrilhaPasse.etiqueta(premio("Fisico"), List.of()));
    assertEquals("lendario", TrilhaPasse.destaque(premio("Fisico"), List.of()));
  }

  @Test
  void digitalRewardsFollowTheProductChosenByTheAdmin() {
    assertFalse(TrilhaPasse.etiqueta(premio("Cupom"), List.of()));
    var digital = premio("Codigo");
    assertTrue(TrilhaPasse.etiqueta(digital, opcao(Produto.Tipo.DIGITAL, "raro", true)));
    assertEquals("raro", TrilhaPasse.destaque(digital, opcao(Produto.Tipo.DIGITAL, "raro", true)));
    assertFalse(TrilhaPasse.etiqueta(digital, opcao(Produto.Tipo.DIGITAL, "epico", false)));
    assertEquals("epico", TrilhaPasse.destaque(digital, opcao(Produto.Tipo.DIGITAL, "epico", false)));
    assertFalse(TrilhaPasse.etiqueta(digital, opcao(Produto.Tipo.DIGITAL, null, true)));
  }
}
