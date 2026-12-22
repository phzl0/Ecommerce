package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.TipoEvento;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.service.EventoProdutosService;
import com.paulo.ecommerce.service.EventoSemanalService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Vitrine dos eventos (só destaque) e eventos sem limite de XP por cliente (22/12/2026). */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
class EventoProdutosIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired EventoProdutosService vitrine;
  @Autowired EventoSemanalService servico;
  @Autowired EventoSemanalRepository eventos;
  @Autowired ProdutoRepository produtos;

  private Produto produto(String sku, Long principal) {
    var p = new Produto();
    p.setNome("Vitrine " + sku);
    p.setSku(sku);
    p.setPreco(new BigDecimal("40.00"));
    p.setEstoque(5);
    p.setTipo(Produto.Tipo.FISICO);
    if (principal != null) p.setProdutoPrincipalId(principal);
    return produtos.saveAndFlush(p);
  }

  private EventoSemanal evento(LocalDateTime inicio) {
    var e = servico.preparar("Vitrine teste", "Teste", inicio, inicio.plusDays(3), 3, 0, 1_000, BigDecimal.ZERO,
        "Selo vitrine", TipoEvento.COMBO);
    return eventos.saveAndFlush(e);
  }

  @Test
  void vitrineGuardaOsSkusEmOrdemTrocaVariacaoPeloPrincipalERecusaOQueNaoExiste() throws Exception {
    String base = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    var a = produto("VA-" + base, null);
    var b = produto("VB-" + base, null);
    produto("VB-" + base + "-M", b.getId());
    var evento = evento(LocalDateTime.now());

    vitrine.definir(evento.id, "vb-" + base + "-m\nVA-" + base + ", VB-" + base);
    assertEquals(java.util.List.of(b.getSku(), a.getSku()), vitrine.skus(evento.id), "variação vira o principal, sem repetir");
    assertThrows(IllegalArgumentException.class, () -> vitrine.definir(evento.id, "NAO-EXISTE-" + base));
    assertEquals(2, vitrine.skus(evento.id).size(), "erro não apaga a lista anterior");
    var muitos = new StringBuilder();
    for (int i = 0; i <= EventoProdutosService.MAXIMO; i++) muitos.append("X").append(i).append('\n');
    assertThrows(IllegalArgumentException.class, () -> vitrine.definir(evento.id, muitos.toString()));

    String json = mvc.perform(get("/api/events/products")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    assertTrue(json.contains("\"eventoId\":" + evento.id) && json.contains(a.getSku()));
    vitrine.definir(evento.id, "");
    assertTrue(vitrine.skus(evento.id).isEmpty());
  }

  @Test
  void eventoNovoNaoTemLimitePorCliente() {
    var evento = evento(LocalDateTime.now().plusHours(1));
    assertEquals(EventoSemanalService.SEM_LIMITE, evento.limiteXp);
  }
}
