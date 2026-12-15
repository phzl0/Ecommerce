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
  void customerCancelsPaidOrderBeforeShippingAndRefundCancelsIt() throws Exception {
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

    var pendentes = reembolso.pendentes(p.getId());
    assertEquals(1, pendentes.size(), "idempotente");
    assertEquals(0, p.getTotal().compareTo(refunds.findById(pendentes.get(0)).orElseThrow().valor));
    assertNotNull(p.getCancelamentoSolicitadoEm());
    assertFalse(postagem.prazos().containsKey(p.getId()), "sai do alerta de postagem");
    assertEquals(1, cancelamentos.aguardandoReembolso().size());

    // A loja não consegue enviar enquanto o cancelamento está pedido.
    envio.iniciar(p.getId());
    envio.conferir(p.getId(), Map.of(p.getItens().get(0).getId(), 2), "operador");
    var erro = assertThrows(IllegalStateException.class,
        () -> envio.enviar(p.getId(), "Transportadora", "COD-1", null));
    assertTrue(erro.getMessage().contains("cancelamento"));

    var a = impactos.prever(p, p.getTotal());
    reembolso.confirmarSimulado(p.getId(), pendentes.get(0), a.token(), true, "admin@example.test");
    assertEquals(Pedido.Status.CANCELADO, pedidos.buscarPorId(p.getId()).getStatus());
    assertEquals(10, produtos.findById(produto.getId()).orElseThrow().getEstoque(), "estoque volta");
    assertTrue(cancelamentos.aguardandoReembolso().isEmpty());
  }

  @Test
  void shippedOrderCannotBeCancelledAndRefusedRefundReturnsToQueue() {
    var p = compra("cancela2@example.test");
    String email = p.getUsuario().getEmail();
    var a = cancelamentos.prever(p.getId(), email);
    Long id = cancelamentos.solicitar(p.getId(), email, "", "cancel-key-002", a.token(), true);
    reembolso.cancelar(p.getId(), id, "admin@example.test");
    assertNull(p.getCancelamentoSolicitadoEm(), "loja recusou: volta para a fila");
    assertTrue(postagem.prazos().containsKey(p.getId()));

    envio.iniciar(p.getId());
    envio.conferir(p.getId(), Map.of(p.getItens().get(0).getId(), 2), "operador");
    envio.enviar(p.getId(), "Transportadora", "COD-2", null);
    var s = cancelamentos.situacao(pedidos.buscarPorId(p.getId()));
    assertFalse(s.podeCancelar());
    assertThrows(IllegalStateException.class, () -> cancelamentos.prever(p.getId(), email));
  }
}
