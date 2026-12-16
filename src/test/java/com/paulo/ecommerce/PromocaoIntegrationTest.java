package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
@AutoConfigureMockMvc
@Transactional
class PromocaoIntegrationTest {
  @Autowired ProdutoService catalogo;
  @Autowired ProdutoRepository produtos;
  @Autowired StorefrontService loja;
  @Autowired PedidoService pedidos;
  @Autowired AvaliacaoRepository avaliacoes;
  @Autowired UsuarioRepository usuarios;
  @Autowired MockMvc mvc;

  private Produto novo(String nome, String custo, String promo, LocalDateTime inicio, LocalDateTime fim) {
    var p = new Produto();
    p.setNome(nome);
    p.setPreco(new BigDecimal("400.00"));
    p.setEstoque(5);
    if (custo != null) p.setCusto(new BigDecimal(custo));
    if (promo != null) p.setPrecoPromocional(new BigDecimal(promo));
    p.setPromocaoInicio(inicio);
    p.setPromocaoFim(fim);
    return catalogo.salvarCadastro(p, null);
  }

  private static void igual(String esperado, BigDecimal valor) {
    assertEquals(0, new BigDecimal(esperado).compareTo(valor), () -> "valor " + valor);
  }

  @Test
  void precoVigenteValeNaVitrineNoFiltroENaCotacao() {
    var agora = LocalDateTime.now();
    var ativa = novo("Promo vigente", "200.00", "310.00", agora.minusHours(1), agora.plusDays(1));
    var futura = novo("Promo futura", "200.00", "310.00", agora.plusDays(1), agora.plusDays(2));
    produtos.flush();

    var card = loja.carregarCatalogo("Promo vigente", null, null, new BigDecimal("350"), "preco-asc").produtos().get(0);
    igual("310.00", card.preco());
    igual("400.00", card.precoOriginal());
    assertTrue(card.freteGratis());
    assertEquals(0, loja.carregarCatalogo("Promo futura", null, null, new BigDecimal("350"), "preco-asc").total());
    var detalhe = loja.carregarProduto(futura.getId());
    igual("400.00", detalhe.preco());
    assertNull(detalhe.precoOriginal());
    assertNull(detalhe.promocaoFim());
    igual("620.00", pedidos.cotar(null, null, List.of(new CheckoutItemRequest(ativa.getId(), 2))).subtotal());

    ativa.setPromocaoFim(agora.minusMinutes(1));
    produtos.flush();
    igual("800.00", pedidos.cotar(null, null, List.of(new CheckoutItemRequest(ativa.getId(), 2))).subtotal());
  }

  @Test
  void promocaoPrecisaDeCustoPeriodoEMargemMinima() {
    var i = LocalDateTime.now().minusHours(1);
    var f = i.plusDays(2);
    // Margem padrão de 20%: custo 200 exige no mínimo 250.
    var erro = assertThrows(IllegalArgumentException.class, () -> novo("Margem", "200.00", "249.99", i, f));
    assertTrue(erro.getMessage().contains("250,00"), erro.getMessage());
    igual("250.00", novo("Margem ok", "200.00", "250.00", i, f).precoAtual());
    assertThrows(IllegalArgumentException.class, () -> novo("Sem custo", null, "300.00", i, f));
    assertThrows(IllegalArgumentException.class, () -> novo("Sem período", "200.00", "300.00", null, null));
    assertThrows(IllegalArgumentException.class, () -> novo("Invertida", "200.00", "300.00", f, i));
    assertThrows(IllegalArgumentException.class, () -> novo("Mais cara", "200.00", "400.00", i, f));
  }

  @Test
  void formularioDoAdminSalvaERecusaPromocao() throws Exception {
    var p = novo("Formulário", null, null, null, null);
    var i = LocalDateTime.now().minusHours(1).withNano(0);
    for (var caso : List.of("249.99", "250.00")) {
      mvc.perform(multipart("/admin/produtos/salvar").with(csrf()).with(user("admin@example.test").roles("ADMIN"))
              .param("id", p.getId().toString()).param("nome", p.getNome()).param("sku", p.getSku())
              .param("preco", "400.00").param("estoque", "5").param("estoqueOriginal", "5").param("tipo", "FISICO")
              .param("publicacao", "PUBLICADO").param("custo", "200.00").param("precoPromocional", caso)
              .param("promocaoInicio", i.toString().substring(0, 16)).param("promocaoFim", i.plusDays(2).toString().substring(0, 16)))
          .andExpect(caso.equals("250.00") ? status().is3xxRedirection() : status().isOk());
      assertEquals(caso.equals("250.00"), produtos.findById(p.getId()).orElseThrow().emPromocao());
    }
  }

  @Test
  void fichaTecnicaEhValidadaEHerdadaPelaVariacao() {
    var raiz = novo("Mouse ficha", null, null, null, null);
    raiz.setFichaTecnica(" Conexão :  USB-C \n\nDPI: 16000\nPolling: 1000 Hz: máximo");
    catalogo.salvarCadastro(raiz, 5);
    var v = new Produto();
    v.setNome(raiz.getNome());
    v.setPreco(new BigDecimal("400.00"));
    v.setCor("Preto");
    v.setProdutoPrincipalId(raiz.getId());
    v = catalogo.salvarCadastro(v, null);
    var ficha = loja.carregarProduto(v.getId()).fichaTecnica();
    assertEquals(3, ficha.size());
    assertEquals("Conexão", ficha.get(0).nome());
    assertEquals("USB-C", ficha.get(0).valor());
    assertEquals("1000 Hz: máximo", ficha.get(2).valor());
    raiz.setFichaTecnica("sem separador");
    assertThrows(IllegalArgumentException.class, () -> catalogo.salvarCadastro(raiz, 5));
  }

  @Test
  void cardSomaAvaliacoesDasVariacoes() {
    var raiz = novo("Família avaliada", null, null, null, null);
    var v = new Produto();
    v.setPreco(new BigDecimal("400.00"));
    v.setEstoque(1);
    v.setTamanho("M");
    v.setProdutoPrincipalId(raiz.getId());
    v.setNome(raiz.getNome());
    v = catalogo.salvarCadastro(v, null);
    var u = new Usuario();
    u.setNome("Avaliador da Silva Dias");
    u.setEmail("avaliador@example.test");
    u.setSenha("hashed");
    TestCpf.titular(u);
    usuarios.saveAndFlush(u);
    for (var par : List.of(new Object[] {raiz, 5}, new Object[] {v, 4})) {
      var a = new Avaliacao();
      a.setUsuario(u);
      a.setProduto((Produto) par[0]);
      a.setNota((Integer) par[1]);
      avaliacoes.saveAndFlush(a);
    }
    var card = loja.carregarCatalogo("Família avaliada", null, null, null, "relevancia").produtos().get(0);
    assertEquals(2, card.totalAvaliacoes());
    assertEquals(4.5, card.mediaAvaliacoes());
    var detalhe = loja.carregarProduto(v.getId());
    assertEquals(2, detalhe.totalAvaliacoes());
    assertEquals(List.of(1L, 1L, 0L, 0L, 0L), detalhe.notasPorEstrela());
    assertEquals("Avaliador D.", detalhe.avaliacoes().get(0).autor());
  }
}
