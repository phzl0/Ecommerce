package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Cliente cancela compra paga antes do envio; reembolso total confirma o cancelamento. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc @Transactional
class CancelamentoIntegrationTest {
  @Autowired PedidoService pedidos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PagamentoService pagamentos;
  @Autowired CancelamentoService cancelamentos;
  @Autowired ReembolsoService reembolso;
  @Autowired PedidoReembolsoRepository refunds;
  @Autowired ImpactoReembolsoService impactos;
  @Autowired ExpedicaoService envio;
  @Autowired PostagemService postagem;
  @Autowired MockMvc mvc;

  private Produto produto;

  private Pedido compra(String email) {
    var u = new Usuario(); u.setNome("Cliente cancela"); u.setEmail(email); u.setSenha("hashed-test");
    TestCpf.titular(u); usuarios.saveAndFlush(u);
    produto = new Produto(); produto.setNome("Mouse teste"); produto.setPreco(new BigDecimal("100"));
    produto.setEstoque(10); produtos.saveAndFlush(produto);
    var f = new CheckoutForm(); f.setNomeDestinatario(u.getNome()); f.setTelefoneContato("11999999999");
    f.setCep("06400000"); f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro");
    f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(email, f, List.of(new CheckoutItemRequest(produto.getId(), 2)),
        UUID.randomUUID().toString());
    pagamentos.simularAprovacao(o.getId());
    return pedidos.buscarPorId(o.getId());
  }

  @Test
  void orderNotYetSeparatedIsRefundedAndCancelledRightAway() throws Exception {
    var p = compra("cancela@example.test");
    String email = p.getUsuario().getEmail();
    assertEquals(Pedido.Status.CONFIRMADO, p.getStatus());
    assertEquals(8, produtos.findById(produto.getId()).orElseThrow().getEstoque());
    assertTrue(cancelamentos.situacao(p).podeCancelar());
    assertTrue(postagem.prazos().containsKey(p.getId()));

    var aviso = mvc.perform(get("/api/account/orders/" + p.getId() + "/operation/cancel-impact")
            .with(user(email).roles("CLIENTE")))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    String token = new com.fasterxml.jackson.databind.ObjectMapper().readTree(aviso).get("token").asText();
    mvc.perform(get("/api/account/orders/" + p.getId() + "/operation/cancel-impact")
            .with(user("outro@example.test").roles("CLIENTE")))
        .andExpect(status().isForbidden());
    String body = "{\"motivo\":\"Comprei por engano\",\"chave\":\"cancel-key-001\",\"token\":\"" + token + "\",\"ciente\":true}";
    for (int i = 0; i < 2; i++)
      mvc.perform(post("/api/account/orders/" + p.getId() + "/operation/cancel").with(user(email).roles("CLIENTE"))
              .with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
          .andExpect(status().isOk());

    var lista = refunds.findByPedidoIdOrderByIdDesc(p.getId());
    assertEquals(1, lista.size(), "idempotente");
    assertEquals("CONFIRMADO", lista.get(0).estado);
    assertEquals(ReembolsoService.AUTOMATICO, lista.get(0).confirmadoPor);
    assertNotNull(lista.get(0).aprovadoAutomaticoEm);
    assertEquals(0, p.getTotal().compareTo(lista.get(0).valor));
    assertEquals(Pedido.Status.CANCELADO, pedidos.buscarPorId(p.getId()).getStatus());
    assertEquals(10, produtos.findById(produto.getId()).orElseThrow().getEstoque(), "estoque volta");
    assertFalse(postagem.prazos().containsKey(p.getId()), "sai do alerta de postagem");
    assertTrue(cancelamentos.aguardandoReembolso().isEmpty());
  }

  @Test
  void separatedOrderWaitsForTheStoreAndIsApprovedWhenTheDeadlinePasses() {
    var p = compra("cancela3@example.test");
    String email = p.getUsuario().getEmail();
    envio.iniciar(p.getId());
    var a = cancelamentos.prever(p.getId(), email);
    Long id = cancelamentos.solicitar(p.getId(), email, "Achei mais barato", "cancel-key-003", a.token(), true);
    assertEquals(List.of(id), reembolso.pendentes(p.getId()), "separação começou: a loja decide");
    var s = cancelamentos.situacao(p);
    assertNotNull(s.confirmarAte());
    assertFalse(s.aprovado());
    assertEquals(1, cancelamentos.aguardandoReembolso().size());

    // A loja não consegue enviar enquanto o cancelamento está pedido.
    envio.conferir(p.getId(), Map.of(p.getItens().get(0).getId(), 2), "operador");
    var erro = assertThrows(IllegalStateException.class,
        () -> envio.enviar(p.getId(), "Transportadora", "COD-1", null));
    assertTrue(erro.getMessage().contains("cancelamento"));

    assertEquals(0, cancelamentos.aprovarVencido(p.getId()), "dentro do prazo nada acontece");
    assertFalse(cancelamentos.prazoVencido().contains(p.getId()));
    p.setCancelamentoSolicitado(java.time.LocalDateTime.now().minusDays(10), p.getCancelamentoMotivo());
    assertTrue(cancelamentos.prazoVencido().contains(p.getId()));
    assertEquals(1, cancelamentos.aprovarVencido(p.getId()));
    assertEquals(Pedido.Status.CANCELADO, pedidos.buscarPorId(p.getId()).getStatus());
    assertEquals(10, produtos.findById(produto.getId()).orElseThrow().getEstoque(), "estoque volta");
    assertEquals(0, cancelamentos.aprovarVencido(p.getId()), "idempotente");
  }

  @Test
  void shippedOrderCannotBeCancelledAndRefusedRefundReturnsToQueue() {
    var p = compra("cancela2@example.test");
    String email = p.getUsuario().getEmail();
    envio.iniciar(p.getId());
    var a = cancelamentos.prever(p.getId(), email);
    Long id = cancelamentos.solicitar(p.getId(), email, "", "cancel-key-002", a.token(), true);
    reembolso.cancelar(p.getId(), id, "admin@example.test");
    assertNull(p.getCancelamentoSolicitadoEm(), "loja recusou: volta para a fila");
    assertTrue(postagem.prazos().containsKey(p.getId()));

    envio.conferir(p.getId(), Map.of(p.getItens().get(0).getId(), 2), "operador");
    envio.enviar(p.getId(), "Transportadora", "COD-2", null);
    var s = cancelamentos.situacao(pedidos.buscarPorId(p.getId()));
    assertFalse(s.podeCancelar());
    assertThrows(IllegalStateException.class, () -> cancelamentos.prever(p.getId(), email));
  }
}
