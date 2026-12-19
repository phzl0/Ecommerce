package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.PedidoService;
import com.paulo.ecommerce.service.RelatorioService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RelatoriosIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired RelatorioService relatorios;
  @Autowired PedidoService pedidos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PagamentoRepository pagamentos;

  private Pedido comprar(String email, String nomeCliente, String preco, boolean pagar) {
    var u = usuarios.findByEmail(email).orElseGet(() -> {
      var n = new Usuario(); n.setNome(nomeCliente); n.setEmail(email); n.setSenha("hashed-test");
      TestCpf.titular(n); return usuarios.saveAndFlush(n);
    });
    var p = new Produto(); p.setNome("Relatório " + UUID.randomUUID()); p.setSku("REL-" + UUID.randomUUID().toString().substring(0, 8));
    p.setPreco(new BigDecimal(preco)); p.setEstoque(10); produtos.saveAndFlush(p);
    var f = new CheckoutForm(); f.setNomeDestinatario("Cliente"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var pedido = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 2)), UUID.randomUUID().toString());
    if (pagar) {
      var pg = new Pagamento(); pg.setPedido(pedido); pg.setStatus(Pagamento.StatusPagamento.APROVADO);
      pg.setValor(pedido.getTotal()); pg.setMetodo(Pagamento.MetodoPagamento.PIX); pagamentos.saveAndFlush(pg); pedido.setPagamento(pg);
      pedidos.atualizarStatus(pedido.getId(), Pedido.Status.CONFIRMADO);
    }
    return pedido;
  }

  @Test
  void salesReportCountsOnlyPaidOrdersAndSplitsPhysical() {
    var pago = comprar("rel-a@example.test", "Cliente A", "50.00", true);
    comprar("rel-a@example.test", "Cliente A", "70.00", false);
    var r = relatorios.vendas(RelatorioService.Periodo.ultimosDias(1));
    assertEquals(1, r.totais().pedidos());
    assertEquals(0, pago.getTotal().compareTo(r.totais().receita()));
    assertEquals(0, new BigDecimal("100.00").compareTo(r.receitaFisicos()));
    assertEquals(1, r.produtos().size());
    assertEquals(2, r.produtos().get(0).quantidade());
    assertEquals(1, r.dias().size());
  }

  @Test
  void periodIsValidated() {
    assertThrows(IllegalArgumentException.class,
        () -> new RelatorioService.Periodo(LocalDate.now(), LocalDate.now().minusDays(1)));
    assertThrows(IllegalArgumentException.class,
        () -> new RelatorioService.Periodo(LocalDate.now().minusDays(400), LocalDate.now()));
  }

  @Test
  void csvExportsEscapeFormulasAndRequireAdmin() throws Exception {
    comprar("rel-formula@example.test", "=HYPERLINK(\"http://x\")", "20.00", true);
    var admin = user("admin-rel@example.test").roles("ADMIN");
    var resposta = mvc.perform(get("/admin/relatorios/pedidos.csv").with(admin))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Disposition", Matchers.containsString("attachment")))
        .andReturn().getResponse();
    String csv = new String(resposta.getContentAsByteArray(), StandardCharsets.UTF_8);
    assertTrue(csv.startsWith("﻿\"Pedido\";\"Número\""));
    assertTrue(csv.contains("\"'=HYPERLINK(\"\"http://x\"\")\""), csv);
    assertTrue(csv.contains("\"Sim\""));

    String clientes = new String(mvc.perform(get("/admin/relatorios/clientes.csv").with(admin))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
    var u = usuarios.findByEmail("rel-formula@example.test").orElseThrow();
    assertTrue(clientes.contains("rel-formula@example.test"));
    assertFalse(clientes.contains(u.getCpf()), "CPF sai mascarado");

    mvc.perform(get("/admin/relatorios/pedidos.csv").with(user("c@example.test").roles("CLIENTE")))
        .andExpect(status().isForbidden());
    mvc.perform(get("/admin/relatorios").with(admin))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("Produtos mais vendidos")));
  }
}
