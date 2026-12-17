package com.paulo.ecommerce;

import static org.hamcrest.Matchers.*;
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
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Página do produto para Google e WhatsApp, comprovante, garantia de fábrica e ordenação do catálogo. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false", "app.url=https://loja.example.test"})
@ActiveProfiles("local") @AutoConfigureMockMvc @Transactional
class VitrineConfiancaIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService compras;
  @Autowired PagamentoService pagamentos;
  @Autowired MockMvc mvc;
  @Autowired com.paulo.ecommerce.config.LojaAssets assets;
  Usuario ana;
  Produto mouse;

  @BeforeEach void dados() {
    ana = new Usuario(); ana.setNome("Ana Teste"); ana.setEmail("confianca-" + UUID.randomUUID() + "@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
    mouse = new Produto(); mouse.setNome("Mouse <Pro> \"X\""); mouse.setPreco(new BigDecimal("199.90")); mouse.setEstoque(5);
    mouse.setMarca("Level"); mouse.setDescricaoCurta("Sensor de 26 mil DPI & 8 botões"); mouse.setImagemUrl("/media/products/mouse.jpg");
    mouse.setGarantiaMeses(12); produtos.saveAndFlush(mouse);
  }

  private Pedido comprar(Produto p, int quantidade) {
    var f = new CheckoutForm();
    f.setNomeDestinatario("Ana Teste"); f.setTelefoneContato("11999999999"); f.setCep("01001000"); f.setLogradouro("Rua Um");
    f.setNumero("10"); f.setBairro("Centro"); f.setCidade("São Paulo"); f.setUf("SP"); f.setPix(true);
    return compras.finalizarPedidoApi(ana.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), quantidade)), UUID.randomUUID().toString());
  }

  @Test
  void productPageCarriesEscapedTitlePreviewAndStructuredData() throws Exception {
    mvc.perform(get("/produto/" + mouse.getId())).andExpect(status().isOk())
        .andExpect(content().string(containsString("<title>Mouse &lt;Pro&gt; &quot;X&quot; | LEVEL COMMERCE</title>")))
        .andExpect(content().string(containsString("<meta property=\"og:image\" content=\"https://loja.example.test/media/products/mouse.jpg\">")))
        .andExpect(content().string(containsString("<link rel=\"canonical\" href=\"https://loja.example.test/produto/" + mouse.getId() + "\">")))
        .andExpect(content().string(containsString("\"@type\":\"Product\"")))
        .andExpect(content().string(containsString("\"price\":\"199.90\"")))
        .andExpect(content().string(containsString("Mouse \\u003cPro\\u003e")))
        .andExpect(content().string(not(containsString("<Pro>"))))
        .andExpect(content().string(containsString("<script type=\"module\" src=\"" + assets.prefixo() + "/main.js\"></script>")))
        .andExpect(content().string(not(containsString("name=\"robots\""))));
    mvc.perform(get("/produto/99999999")).andExpect(status().isNotFound())
        .andExpect(content().string(containsString("noindex")));
    mvc.perform(get("/conta")).andExpect(status().isOk()).andExpect(content().string(containsString("noindex")));
    mvc.perform(get("/robots.txt")).andExpect(status().isOk())
        .andExpect(content().string(containsString("Disallow: /admin")))
        .andExpect(content().string(containsString("Sitemap: https://loja.example.test/sitemap.xml")));
    mvc.perform(get("/sitemap.xml")).andExpect(status().isOk())
        .andExpect(content().string(containsString("<loc>https://loja.example.test/produto/" + mouse.getId() + "</loc>")));
  }

  @Test
  void warrantyShowsOnProductAndIsKeptOnTheOrder() throws Exception {
    mvc.perform(get("/api/store/products/" + mouse.getId())).andExpect(status().isOk()).andExpect(jsonPath("$.garantiaMeses").value(12));
    var pedido = comprar(mouse, 1);
    mouse.setGarantiaMeses(24); produtos.saveAndFlush(mouse);
    assertEquals(12, pedido.getItens().get(0).getGarantiaMeses());
  }

  @Test
  void receiptOnlyForOwnerAfterApproval() throws Exception {
    var pedido = comprar(mouse, 2);
    String url = "/pedidos/" + pedido.getId() + "/comprovante";
    mvc.perform(get(url).with(user(ana.getEmail()).roles("CLIENTE"))).andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/pedidos/" + pedido.getId()));
    pagamentos.simularAprovacao(pedido.getId());
    mvc.perform(get(url).with(user(ana.getEmail()).roles("CLIENTE"))).andExpect(status().isOk())
        .andExpect(content().string(containsString("Comprovante de compra")))
        .andExpect(content().string(containsString(pedido.getNumero())))
        .andExpect(content().string(containsString("não é documento fiscal")))
        .andExpect(content().string(containsString("12 meses de fábrica")))
        .andExpect(content().string(containsString("R$ 399,80")))
        .andExpect(content().string(not(containsString(ana.getCpf()))));
    mvc.perform(get(url).with(user("outra-pessoa@example.test").roles("CLIENTE"))).andExpect(status().isForbidden());
    mvc.perform(get(url)).andExpect(status().is3xxRedirection())
        .andExpect(redirectedUrl("/login?returnUrl=%2Fpedidos%2F" + pedido.getId() + "%2Fcomprovante"));
  }

  @Test
  void catalogSortsByBestSellersAndBestRated() throws Exception {
    var teclado = new Produto(); teclado.setNome("Teclado ordenação"); teclado.setPreco(new BigDecimal("150.00")); teclado.setEstoque(20);
    produtos.saveAndFlush(teclado);
    pagamentos.simularAprovacao(comprar(teclado, 3).getId());
    mvc.perform(get("/api/store/catalog").param("ordenacao", "mais-vendidos")).andExpect(status().isOk())
        .andExpect(jsonPath("$.produtos[0].id").value(teclado.getId()));
    mvc.perform(get("/api/store/catalog").param("ordenacao", "avaliados")).andExpect(status().isOk());
  }
}
