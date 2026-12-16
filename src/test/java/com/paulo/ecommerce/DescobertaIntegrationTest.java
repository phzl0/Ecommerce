package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Avisos de produto, busca, filtros, vistos recentemente e fotos de avaliação. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class DescobertaIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired AvisoEstoqueRepository avisos;
  @Autowired AvisoProdutoService servico;
  @Autowired FavoritoService favoritos;
  @Autowired AnexoClienteRepository anexos;
  @Autowired AnexoService fotos;
  @Autowired AvaliacaoRepository avaliacoes;
  @Autowired StorefrontService loja;
  @MockitoSpyBean EmailService emails;
  @Autowired MockMvc mvc;
  Usuario ana;

  @BeforeEach void conta() {
    ana = new Usuario(); ana.setNome("Ana Teste"); ana.setEmail("descoberta@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
  }

  private Produto produto(String nome, String marca, String preco, int estoque) {
    var p = new Produto(); p.setNome(nome); p.setMarca(marca); p.setPreco(new BigDecimal(preco)); p.setEstoque(estoque);
    return produtos.saveAndFlush(p);
  }

  private MockHttpServletRequestBuilder como(MockHttpServletRequestBuilder r) {
    return r.with(user(ana.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  @Test void stockAlertIsSentOnceWhenTheProductReturns() throws Exception {
    var p = produto("Volante esgotado", "Zyx", "100", 0); String url = "/api/account/stock-alerts/" + p.getId();
    mvc.perform(put(url).with(csrf())).andExpect(status().isUnauthorized());
    for (int i = 0; i < 2; i++) mvc.perform(como(put(url))).andExpect(status().isNoContent());
    mvc.perform(como(get(url))).andExpect(jsonPath("$.ativo").value(true));
    Long id = avisos.findByUsuarioId(ana.getId()).get(0).id;
    assertFalse(servico.paraAvisar().contains(id));
    servico.avisarEstoque(id);
    Mockito.verify(emails, Mockito.never()).enviarAvisoEstoque(Mockito.any(), Mockito.any(), Mockito.any());
    p.setEstoque(2); produtos.saveAndFlush(p);
    assertTrue(servico.paraAvisar().contains(id));
    servico.avisarEstoque(id); servico.avisarEstoque(id);
    Mockito.verify(emails, Mockito.times(1)).enviarAvisoEstoque(Mockito.any(), Mockito.eq("Volante esgotado"), Mockito.eq(p.getId()));
    mvc.perform(como(put(url))).andExpect(status().isBadRequest());
  }

  @Test void favoriteDiscountNeedsConsentAndDoesNotRepeat() {
    var p = produto("Cadeira favorita", "Zyx", "500", 3); favoritos.adicionar(ana.getEmail(), p.getId());
    p.setPrecoPromocional(new BigDecimal("450")); produtos.saveAndFlush(p);
    servico.avisarDescontos(ana.getId());
    servico.definirDesconto(ana.getEmail(), true); // 450 já estava no ar ao pedir o aviso
    servico.avisarDescontos(ana.getId());
    Mockito.verify(emails, Mockito.never()).enviarFavoritoComDesconto(Mockito.any(), Mockito.any());
    p.setPrecoPromocional(new BigDecimal("400")); produtos.saveAndFlush(p);
    servico.avisarDescontos(ana.getId()); servico.avisarDescontos(ana.getId());
    Mockito.verify(emails, Mockito.times(1)).enviarFavoritoComDesconto(Mockito.any(), Mockito.any());
    p.setPrecoPromocional(null); produtos.saveAndFlush(p); servico.avisarDescontos(ana.getId());
    p.setPrecoPromocional(new BigDecimal("450")); produtos.saveAndFlush(p); servico.avisarDescontos(ana.getId());
    Mockito.verify(emails, Mockito.times(2)).enviarFavoritoComDesconto(Mockito.any(), Mockito.any());
    servico.definirDesconto(ana.getEmail(), false);
    p.setPrecoPromocional(new BigDecimal("300")); produtos.saveAndFlush(p); servico.avisarDescontos(ana.getId());
    Mockito.verify(emails, Mockito.times(2)).enviarFavoritoComDesconto(Mockito.any(), Mockito.any());
  }

  @Test void searchIgnoresAccentsToleratesTyposAndPrefersExactMatches() throws Exception {
    var p = produto("Teclado Mecânico Zyrion", "Zyrion", "300", 3);
    for (String busca : List.of("mecanico zyrion", "ZYRION teclado", "zyr")) {
      var r = loja.carregarCatalogo(busca, null, null, null, "relevancia");
      assertEquals(List.of(p.getId()), r.produtos().stream().map(c -> c.id()).toList(), busca); assertFalse(r.buscaAproximada());
    }
    for (String busca : List.of("zyrino", "teclado ziryon", "tecaldo zyrion")) {
      var r = loja.carregarCatalogo(busca, null, null, null, "relevancia");
      assertEquals(List.of(p.getId()), r.produtos().stream().map(c -> c.id()).toList(), busca); assertTrue(r.buscaAproximada());
    }
    assertEquals(0, loja.carregarCatalogo("geladeira zyrion", null, null, null, "relevancia").total());
    mvc.perform(get("/api/store/suggest").param("q", "zirion")).andExpect(status().isOk()).andExpect(jsonPath("$.produtos[0].id").value(p.getId()));
    mvc.perform(get("/api/store/suggest").param("q", "z")).andExpect(jsonPath("$.produtos.length()").value(0));
  }

  @Test void filtersByBrandFreeShippingAndPixDiscount() throws Exception {
    var caro = produto("Filtro caro", "Qwz", "5000", 3); var barato = produto("Filtro barato", "Qwz", "10", 3);
    var encerrado = produto("Filtro encerrado", "Qwz", "20", 3);
    barato.setPrecoPromocional(new BigDecimal("9")); produtos.saveAndFlush(barato);
    encerrado.setPrecoPromocional(new BigDecimal("15")); encerrado.setPromocaoFim(LocalDateTime.now().minusDays(1)); produtos.saveAndFlush(encerrado);
    mvc.perform(get("/api/store/catalog").param("marca", "qwz")).andExpect(jsonPath("$.total").value(3))
        .andExpect(jsonPath("$.marcas", org.hamcrest.Matchers.hasItem("Qwz")));
    mvc.perform(get("/api/store/catalog").param("marca", "Qwz").param("freteGratis", "true"))
        .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.produtos[0].id").value(caro.getId()));
    mvc.perform(get("/api/store/catalog").param("marca", "Qwz").param("pix", "true"))
        .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.produtos[0].id").value(barato.getId()));
  }

  @Test void recentlyViewedKeepsTheOrderAndHidesUnpublished() throws Exception {
    var a = produto("Visto A", "Zyx", "10", 1); var b = produto("Visto B", "Zyx", "10", 1); var c = produto("Visto C", "Zyx", "10", 1);
    c.setAtivo(false); produtos.saveAndFlush(c);
    mvc.perform(get("/api/store/products").param("ids", b.getId() + "," + c.getId() + "," + a.getId()))
        .andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].id").value(b.getId())).andExpect(jsonPath("$[1].id").value(a.getId()));
  }

  private AnexoCliente foto() {
    var f = new AnexoCliente(); f.usuarioId = ana.getId(); f.arquivo = java.util.UUID.randomUUID() + ".jpg"; f.criadoEm = LocalDateTime.now();
    return anexos.saveAndFlush(f);
  }

  @Test void reviewPhotosArePublicOnlyAfterReviewAndAdminCanRemoveThem() throws Exception {
    var p = produto("Produto com foto", "Zyx", "10", 1);
    var review = new Avaliacao(); review.setUsuario(ana); review.setProduto(p); review.setNota(5); avaliacoes.saveAndFlush(review);
    var a = foto(); var b = foto(); var atendimento = foto();
    fotos.vincular(ana.getId(), List.of(atendimento.id), AnexoCliente.Contexto.ATENDIMENTO, 1L);
    fotos.substituir(ana.getId(), List.of(a.id, b.id), AnexoCliente.Contexto.AVALIACAO, review.getId());
    mvc.perform(get("/api/store/products/" + p.getId())).andExpect(jsonPath("$.avaliacoes[0].fotos.length()").value(2));
    fotos.substituir(ana.getId(), List.of(b.id), AnexoCliente.Contexto.AVALIACAO, review.getId());
    mvc.perform(get("/api/store/products/" + p.getId())).andExpect(jsonPath("$.avaliacoes[0].fotos[0]").value(b.id)).andExpect(jsonPath("$.avaliacoes[0].fotos.length()").value(1));
    assertThrows(RuntimeException.class, () -> fotos.abrirDeAvaliacao(atendimento.id));
    assertNotNull(fotos.abrirDeAvaliacao(b.id));
    mvc.perform(get("/admin/avaliacoes").with(user("adm@example.test").roles("ADMIN"))).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("review-photos/" + b.id)));
    mvc.perform(como(post("/admin/avaliacoes/fotos/" + b.id + "/remover"))).andExpect(status().isForbidden());
    mvc.perform(post("/admin/avaliacoes/fotos/" + b.id + "/remover").with(user("adm@example.test").roles("ADMIN")).with(csrf())).andExpect(status().is3xxRedirection());
    mvc.perform(get("/api/store/products/" + p.getId())).andExpect(jsonPath("$.avaliacoes[0].fotos.length()").value(0));
  }
}
