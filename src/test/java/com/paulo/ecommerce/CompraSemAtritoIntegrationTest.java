package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import com.paulo.ecommerce.service.email.EmailEnvio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Endereço, estoque, produto digital, busca por sinônimo e recuperação de senha na compra. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class CompraSemAtritoIntegrationTest {
  private static final String ENDERECO = """
      ,"nome":"Pessoa Teste","telefone":"11999999999","cep":"01001-000","endereco":"Rua Um","numero":"10","bairro":"Centro","cidade":"São Paulo","estado":"sp"
      """;
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoRepository pedidos;
  @Autowired EnderecoEntregaRepository enderecos;
  @Autowired StorefrontService loja;
  @Autowired RecuperacaoSenhaService recuperacao;
  @Autowired DigitalService digitais;
  @MockitoSpyBean EmailEnvio envio;
  @Autowired MockMvc mvc;
  Usuario ana;

  @BeforeEach void conta() {
    ana = new Usuario(); ana.setNome("Ana Teste"); ana.setEmail("atrito@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
  }

  private Produto produto(String nome, Produto.Tipo tipo) {
    var p = new Produto(); p.setNome(nome); p.setTipo(tipo); p.setPreco(BigDecimal.TEN); p.setEstoque(5);
    return produtos.saveAndFlush(p);
  }

  private ResultActions comprar(Produto p, String extra) throws Exception {
    return mvc.perform(post("/api/checkout/orders").with(user(ana.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content("{\"idempotencyKey\":\"" + UUID.randomUUID() + "\",\"pagamento\":\"pix\",\"itens\":[{\"produtoId\":" + p.getId() + ",\"quantidade\":1}]" + extra + "}"));
  }

  @Test void missingAddressIsReportedFieldByFieldAndCreatesNoOrder() throws Exception {
    var p = produto("Mouse atrito", Produto.Tipo.FISICO);
    comprar(p, "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.campos.length()").value(8))
        .andExpect(jsonPath("$.campos.cep").value("Informe o CEP."));
    comprar(p, ENDERECO.replace("01001-000", "123")).andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.campos.length()").value(1)).andExpect(jsonPath("$.campos.cep").value("O CEP tem 8 números."));
    assertEquals(0, pedidos.findByUsuarioIdOrderByDataPedidoDesc(ana.getId()).size());
  }

  @Test void purchaseAddressIsSavedOnceAndOnlyWhenAsked() throws Exception {
    var p = produto("Mouse atrito", Produto.Tipo.FISICO);
    comprar(p, ENDERECO).andExpect(status().isOk());
    assertEquals(0, enderecos.countByUsuarioId(ana.getId()));
    for (String rua : List.of("Rua Um", "rua um", "Rua Dois"))
      comprar(p, ENDERECO.replace("Rua Um", rua) + ",\"salvarEndereco\":true").andExpect(status().isOk());
    var salvos = enderecos.findByUsuarioIdOrderByPrincipalDescIdDesc(ana.getId());
    assertEquals(List.of("Rua Um", "Rua Dois"), salvos.stream().map(e -> e.endereco).toList());
    assertEquals("01001000", salvos.get(0).cep); assertEquals("SP", salvos.get(0).estado);
    assertTrue(salvos.get(0).principal); assertFalse(salvos.get(1).principal);
  }

  @Test void digitalOnlyOrderNeedsNoAddress() throws Exception {
    var arquivo = produto("Arquivo atrito", Produto.Tipo.DIGITAL);
    digitais.arquivo(arquivo.getId(), "demo.txt", "conteudo".getBytes());
    mvc.perform(post("/api/checkout/quote").with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content("{\"itens\":[{\"produtoId\":" + arquivo.getId() + ",\"quantidade\":1}]}")).andExpect(jsonPath("$.soDigital").value(true));
    comprar(arquivo, ",\"salvarEndereco\":true").andExpect(status().isOk());
    var pedido = pedidos.findByUsuarioIdOrderByDataPedidoDesc(ana.getId()).get(0);
    assertNull(pedido.getEnderecoEntrega()); assertEquals("Ana Teste", pedido.getNomeDestinatario());
    assertEquals(0, pedido.getFrete().signum()); assertEquals(0, enderecos.countByUsuarioId(ana.getId()));
  }

  @Test void quoteReportsStockInsteadOfFailingButTheOrderStillRefuses() throws Exception {
    var p = produto("Mouse atrito", Produto.Tipo.FISICO);
    String itens = "\"itens\":[{\"produtoId\":" + p.getId() + ",\"quantidade\":9},{\"produtoId\":999999,\"quantidade\":1}]";
    mvc.perform(post("/api/checkout/quote").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{" + itens + "}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.estoques." + p.getId()).value(5))
        .andExpect(jsonPath("$.estoques.999999").value(0)).andExpect(jsonPath("$.subtotal").value(50));
    mvc.perform(post("/api/checkout/orders").with(user(ana.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON)
        .content("{\"idempotencyKey\":\"" + UUID.randomUUID() + "\",\"pagamento\":\"pix\"," + itens.replace(",{\"produtoId\":999999,\"quantidade\":1}", "") + ENDERECO + "}"))
        .andExpect(status().isBadRequest());
    assertEquals(5, produtos.findById(p.getId()).orElseThrow().getEstoque());
  }

  @Test void searchUnderstandsOtherNamesForTheSameProduct() {
    var fone = produto("Headphone Zatrix", Produto.Tipo.FISICO);
    var caixa = produto("Speaker Zatrix", Produto.Tipo.FISICO);
    var relogio = produto("Smartwatch Zatrix", Produto.Tipo.FISICO);
    for (var caso : java.util.Map.of("fone de ouvido zatrix", fone, "fones zatrix", fone, "caixa de som zatrix", caixa, "relógio zatrix", relogio).entrySet()) {
      var r = loja.carregarCatalogo(caso.getKey(), null, null, null, "relevancia");
      assertEquals(List.of(caso.getValue().getId()), r.produtos().stream().map(c -> c.id()).toList(), caso.getKey());
      assertFalse(r.buscaAproximada());
    }
    // A palavra digitada vem antes do sinônimo.
    var exato = produto("Fone Zatrix", Produto.Tipo.FISICO);
    assertEquals(exato.getId(), loja.carregarCatalogo("fone zatrix", null, null, null, "relevancia").produtos().get(0).id());
  }

  @Test void passwordRecoveryFollowsTheMailServerNotTheLocalProfile() throws Exception {
    Mockito.doReturn(true).when(envio).habilitado();
    assertTrue(recuperacao.habilitada()); assertFalse(recuperacao.demonstracaoLocal());
    mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.recuperacaoSenha").value(true)).andExpect(jsonPath("$.ambienteLocal").value(false));
    Mockito.doReturn(false).when(envio).habilitado();
    mvc.perform(get("/api/auth/me")).andExpect(jsonPath("$.recuperacaoSenha").value(false));
  }
}
