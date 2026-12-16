package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.service.FreteService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
class FreteIntegrationTest {
  @Autowired FreteService frete;
  @Autowired org.springframework.test.web.servlet.MockMvc mvc;
  @Autowired com.paulo.ecommerce.repository.ProdutoRepository produtos;

  @Test
  void productPageQuotesOneUnitWithoutLogin() throws Exception {
    var p = new Produto(); p.setNome("Mousepad"); p.setPreco(new BigDecimal("80.00")); p.setEstoque(3);
    p.setPesoKg(new BigDecimal("0.400")); produtos.saveAndFlush(p);
    var get = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/store/products/" + p.getId() + "/shipping");
    var json = org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.valor");
    var ok = org.springframework.test.web.servlet.result.MockMvcResultMatchers.status();
    mvc.perform(get.param("uf", "ba")).andExpect(ok.isOk()).andExpect(json.value(29.9))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.prazoMax").value(11))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.uf").value("BA"));
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .get("/api/store/products/" + p.getId() + "/shipping").param("uf", "XX")).andExpect(ok.isBadRequest());
    p.setAtivo(false); produtos.saveAndFlush(p);
    mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
        .get("/api/store/products/" + p.getId() + "/shipping").param("uf", "SP")).andExpect(ok.isNotFound());
  }

  private static Produto produto(Produto.Tipo tipo, String pesoKg) {
    var p = new Produto();
    p.setTipo(tipo);
    p.setPesoKg(pesoKg == null ? null : new BigDecimal(pesoKg));
    return p;
  }

  private static BigDecimal r(String v) { return new BigDecimal(v); }

  @Test
  void priceDependsOnRegionAndWeight() {
    var leve = List.of(new FreteService.Item(produto(Produto.Tipo.FISICO, "0.300"), 2)); // 0,6 kg
    var sp = frete.cotar("sp", leve, r("100"));
    assertEquals(0, r("19.90").compareTo(sp.valor()));
    assertEquals(3, sp.prazoMin()); // 1 dia para postar + 2
    assertEquals(6, sp.prazoMax());
    var am = frete.cotar("AM", leve, r("100"));
    assertEquals(0, r("34.90").compareTo(am.valor()));
    assertEquals(15, am.prazoMax());

    // 2,5 kg no Sul: 22,90 + 2 kg adicionais (1,5 arredondado para cima) × 4,50
    var pesado = List.of(new FreteService.Item(produto(Produto.Tipo.FISICO, "2.500"), 1));
    assertEquals(0, r("31.90").compareTo(frete.cotar("RS", pesado, r("100")).valor()));
    // Sem peso cadastrado usa o padrão (0,5 kg).
    var semPeso = List.of(new FreteService.Item(produto(Produto.Tipo.FISICO, null), 2));
    assertEquals(0, r("19.90").compareTo(frete.cotar("RJ", semPeso, r("100")).valor()));
  }

  @Test
  void freeShippingDigitalOnlyAndMissingState() {
    var item = List.of(new FreteService.Item(produto(Produto.Tipo.FISICO, "1.000"), 1));
    var gratis = frete.cotar("PA", item, r("299.00"));
    assertTrue(gratis.gratis());
    assertEquals(0, BigDecimal.ZERO.compareTo(gratis.valor()));
    assertNotNull(gratis.prazoMin(), "frete grátis ainda mostra prazo");

    var digital = frete.cotar(null, List.of(new FreteService.Item(produto(Produto.Tipo.DIGITAL, null), 1)), r("50"));
    assertEquals(0, BigDecimal.ZERO.compareTo(digital.valor()));
    assertNull(digital.prazoMin());

    assertNull(frete.cotar(null, item, r("50")).valor(), "sem UF ainda não há frete");
    assertThrows(IllegalArgumentException.class, () -> frete.cotar("XX", item, r("50")));
  }

  @Test
  void adminEditsAreValidatedAndApplied() {
    frete.tabela();
    var item = List.of(new FreteService.Item(produto(Produto.Tipo.FISICO, "0.500"), 1));
    frete.salvar(List.of(new FreteService.Ajuste("SUDESTE", r("15.00"), r("3.00"), 1, 3)), null, r("0.4"), 0, 12, "admin@test");
    var c = frete.cotar("MG", item, r("1000"));
    assertEquals(0, r("15.00").compareTo(c.valor()), "frete grátis desligado");
    assertEquals(1, c.prazoMin());
    assertThrows(IllegalArgumentException.class, () -> frete.salvar(
        List.of(new FreteService.Ajuste("SUDESTE", r("15"), r("3"), 5, 2)), null, r("0.4"), 0, 12, "admin@test"));
    assertThrows(IllegalArgumentException.class, () -> frete.salvar(
        List.of(new FreteService.Ajuste("SUDESTE", r("-1"), r("3"), 1, 2)), null, r("0.4"), 0, 12, "admin@test"));
  }

  @Test
  void estimateTextUsesBusinessDays() {
    assertEquals("Chega em 3 a 6 dias úteis após a aprovação do pagamento", FreteService.previsao(3, 6, null));
    // Sexta 18/12/2026 + 1 dia útil = segunda 21/12; + 3 = quarta 23/12.
    assertEquals("Previsão de entrega: entre 21/12 e 23/12", FreteService.previsao(1, 3, LocalDate.of(2026, 12, 18)));
    assertNull(FreteService.previsao(null, null, null));
  }
}
