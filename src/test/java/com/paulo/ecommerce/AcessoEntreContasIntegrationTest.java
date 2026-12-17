package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Um cliente nunca abre nem altera o pedido de outro trocando o número na URL. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class AcessoEntreContasIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoRepository pedidos;
  @Autowired MockMvc mvc;

  private Usuario usuario(String email) {
    var u = new Usuario(); u.setNome("Pessoa Teste"); u.setEmail(email); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder r) {
    return r.with(user(u.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  @Test void anotherCustomerCannotSeeOrChangeTheOrder() throws Exception {
    String s = UUID.randomUUID().toString().substring(0, 8);
    var ana = usuario("idor-ana-" + s + "@example.test");
    var bia = usuario("idor-bia-" + s + "@example.test");
    var p = new Produto(); p.setNome("Mouse IDOR"); p.setPreco(BigDecimal.TEN); p.setEstoque(5); produtos.saveAndFlush(p);
    String corpo = "{\"idempotencyKey\":\"" + UUID.randomUUID() + "\",\"nome\":\"Ana\",\"telefone\":\"11999999999\",\"cep\":\"01001-000\","
        + "\"endereco\":\"Rua A\",\"numero\":\"10\",\"bairro\":\"Centro\",\"cidade\":\"São Paulo\",\"estado\":\"SP\","
        + "\"salvarEndereco\":false,\"pagamento\":\"pix\",\"cupom\":\"\",\"itens\":[{\"produtoId\":" + p.getId() + ",\"quantidade\":1}]}";
    var r = mvc.perform(como(ana, post("/api/checkout/orders")).content(corpo)).andReturn().getResponse();
    assertEquals(200, r.getStatus(), r.getContentAsString());
    Long id = pedidos.findAll().stream().filter(x -> x.getUsuario() != null && ana.getId().equals(x.getUsuario().getId()))
        .findFirst().orElseThrow().getId();

    // A dona abre o próprio pedido.
    assertEquals(200, mvc.perform(como(ana, get("/api/account/orders/" + id))).andReturn().getResponse().getStatus());
    var rotas = new MockHttpServletRequestBuilder[] {
        get("/api/account/orders/" + id),
        post("/api/account/orders/" + id + "/cancel").content("{}"),
        post("/api/account/orders/" + id + "/payment").content("{\"pagamento\":\"cartao\"}"),
        get("/pedidos/" + id + "/comprovante"),
        post("/pagamento/iniciar/" + id),
        get("/api/account/orders/" + id + "/operation/cancel-impact"),
        post("/api/account/orders/" + id + "/operation/received"),
        post("/api/account/orders/" + id + "/operation/messages").content("{\"mensagem\":\"oi\",\"chave\":\"" + UUID.randomUUID() + "\"}"),
        post("/api/account/orders/" + id + "/operation/not-received").content("{\"relato\":\"Não chegou nada até agora.\",\"chave\":\"" + UUID.randomUUID() + "\"}"),
    };
    for (var rota : rotas) {
      var pedidoHttp = rota.buildRequest(new org.springframework.mock.web.MockServletContext());
      String nome = pedidoHttp.getMethod() + " " + pedidoHttp.getRequestURI();
      var resposta = mvc.perform(como(bia, rota)).andReturn().getResponse();
      var pedido = resposta.getContentAsString();
      assertTrue(resposta.getStatus() >= 400 || resposta.getStatus() == 302 && !String.valueOf(resposta.getRedirectedUrl()).contains("/pedidos/" + id),
          nome + " -> " + resposta.getStatus() + " " + resposta.getRedirectedUrl());
      assertFalse(pedido.contains("Rua A"), nome + " vazou o endereço");
    }
    // A página do pedido é só a casca da loja: os dados vêm da API acima.
    assertFalse(mvc.perform(como(bia, get("/pedidos/" + id))).andReturn().getResponse().getContentAsString().contains("Rua A"));
    var depois = pedidos.findById(id).orElseThrow();
    assertNotEquals(Pedido.Status.CANCELADO, depois.getStatus());
  }
}
