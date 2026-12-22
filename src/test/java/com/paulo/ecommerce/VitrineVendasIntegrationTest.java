package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Filtros com contagem, opiniões úteis, salvar para depois, frete grátis e cupons divulgados. */
@SpringBootTest @AutoConfigureMockMvc @Transactional
class VitrineVendasIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired AvaliacaoRepository avaliacoes;
  @Autowired StorefrontService loja;
  @Autowired SacolaService sacola;
  @Autowired PedidoService pedidos;
  @Autowired CupomCampanhaService cupons;
  @Autowired FreteService frete;
  @Autowired org.springframework.transaction.PlatformTransactionManager transacoes;
  @Autowired MockMvc mvc;
  Usuario ana;
  Usuario bia;

  @BeforeEach void contas() { ana = conta("Ana Teste", "ana.vitrine@example.test"); bia = conta("Bia Teste", "bia.vitrine@example.test"); }

  private Usuario conta(String nome, String email) {
    var u = new Usuario(); u.setNome(nome); u.setEmail(email); u.setSenha("hashed-test");
    u.setRole(Usuario.Role.CLIENTE); return usuarios.saveAndFlush(u);
  }

  private Produto produto(String nome, String marca, String preco, String cor, Long principal) {
    var p = new Produto(); p.setNome(nome); p.setMarca(marca); p.setPreco(new BigDecimal(preco)); p.setEstoque(5);
    p.setCor(cor); p.setTipo(Produto.Tipo.FISICO); p.setProdutoPrincipalId(principal);
    return produtos.saveAndFlush(p);
  }

  private Avaliacao avaliar(Usuario quem, Produto p, int nota) {
    var a = new Avaliacao(); a.setUsuario(quem); a.setProduto(p); a.setNota(nota); a.setComentario("Nota " + nota);
    return avaliacoes.saveAndFlush(a);
  }

  private MockHttpServletRequestBuilder como(Usuario u, MockHttpServletRequestBuilder r) {
    return r.with(user(u.getEmail()).roles("CLIENTE")).with(csrf()).contentType(MediaType.APPLICATION_JSON);
  }

  private long total(String marca, boolean gratis, boolean pix, int nota, String cor, BigDecimal max) {
    return loja.carregarCatalogo("qwixo", null, null, max, "relevancia", cor, "", "", 0,
        new StorefrontService.Filtros(marca, gratis, pix, nota)).total();
  }

  @Test void everyFilterCountMatchesWhatTheCatalogReturns() {
    var limite = frete.config().gratisAcima;
    var caro = produto("Qwixo caro", "Alfa", limite.toPlainString(), "Preto", null);
    produto("Qwixo caro", "Alfa", limite.add(BigDecimal.TEN).toPlainString(), "Azul", caro.getId());
    var barato = produto("Qwixo barato", "alfa", "50", "preto", null);
    barato.setPrecoPromocional(new BigDecimal("45")); produtos.saveAndFlush(barato);
    var vencido = produto("Qwixo vencido", "Beta", "60", "Azul", null);
    vencido.setPrecoPromocional(new BigDecimal("50")); vencido.setPromocaoFim(LocalDateTime.now().minusDays(1)); produtos.saveAndFlush(vencido);
    avaliar(ana, caro, 5); avaliar(bia, caro, 4); avaliar(ana, vencido, 2);

    for (var max : new BigDecimal[] {null, new BigDecimal("55")})
      for (String cor : List.of("", "PRETO")) for (String marca : List.of("", "ALFA"))
        for (int nota : new int[] {0, 4}) for (boolean pix : new boolean[] {false, true}) {
          var r = loja.carregarCatalogo("qwixo", null, null, max, "relevancia", cor, "", "", 0,
              new StorefrontService.Filtros(marca, false, pix, nota));
          var f = r.filtros();
          f.marcas().forEach(o -> assertEquals(total(o.valor(), false, pix, nota, cor, max), o.total(), "marca " + o));
          f.cores().forEach(o -> assertEquals(total(marca, false, pix, nota, o.valor(), max), o.total(), "cor " + o));
          f.notas().forEach(o -> assertEquals(total(marca, false, pix, Integer.parseInt(o.valor()), cor, max), o.total(), "nota " + o));
          assertEquals(total(marca, true, pix, nota, cor, max), f.freteGratis());
          assertEquals(total(marca, false, true, nota, cor, max), f.pix());
        }
    var todos = loja.carregarCatalogo("qwixo", null, null, null, "relevancia").filtros();
    assertEquals(2, todos.marcas().size());
    assertEquals(2, todos.marcas().get(0).total());
    assertEquals(1, todos.pix());
    assertEquals(1, todos.freteGratis());
  }

  @Test void helpfulVotesCountOncePerCustomerAndOrderReviews() throws Exception {
    var p = produto("Qwixo opinado", "Alfa", "50", null, null);
    var antiga = avaliar(ana, p, 2); avaliar(bia, p, 5);
    String voto = "/api/account/review-votes/" + antiga.getId(), lista = "/api/store/products/" + p.getId() + "/reviews";
    mvc.perform(put(voto).with(csrf())).andExpect(status().isUnauthorized());
    mvc.perform(como(ana, put(voto))).andExpect(status().isBadRequest());
    for (int i = 0; i < 2; i++) mvc.perform(como(bia, put(voto))).andExpect(jsonPath("$.uteis").value(1));
    mvc.perform(get(lista)).andExpect(jsonPath("$.total").value(2)).andExpect(jsonPath("$.itens[0].nota").value(2))
        .andExpect(jsonPath("$.itens[0].votada").value(false));
    mvc.perform(como(bia, get(lista))).andExpect(jsonPath("$.itens[0].votada").value(true)).andExpect(jsonPath("$.itens[1].propria").value(true));
    mvc.perform(get(lista + "?ordem=maior-nota&limite=1")).andExpect(jsonPath("$.itens.length()").value(1)).andExpect(jsonPath("$.itens[0].nota").value(5));
    mvc.perform(get(lista + "?nota=2")).andExpect(jsonPath("$.total").value(1));
    mvc.perform(get(lista + "?ordem=sorte")).andExpect(status().isBadRequest());
    mvc.perform(como(bia, delete(voto))).andExpect(jsonPath("$.uteis").value(0)).andExpect(jsonPath("$.votada").value(false));
  }

  @Test void savedForLaterStaysInTheAccountAndOutOfThePurchase() {
    var p = produto("Qwixo salvo", "Alfa", "50", null, null); var q = produto("Qwixo comprado", "Alfa", "70", null, null);
    sacola.substituir(ana.getEmail(), List.of(new SacolaService.Entrada(p.getId(), 2, true), new SacolaService.Entrada(q.getId(), 1, false)));
    var itens = sacola.listar(ana.getEmail());
    assertTrue(itens.get(0).salvo()); assertEquals(2, itens.get(0).quantity()); assertFalse(itens.get(1).salvo());
    // O visitante pôs o mesmo produto na sacola: volta para a compra.
    assertFalse(sacola.juntar(ana.getEmail(), List.of(new SacolaService.Entrada(p.getId(), 1, false))).get(0).salvo());
  }

  @Test void quoteTellsHowMuchIsMissingForFreeShipping() {
    var limite = frete.config().gratisAcima;
    var p = produto("Qwixo frete", "Alfa", limite.subtract(BigDecimal.TEN).toPlainString(), null, null);
    var um = pedidos.cotar(null, null, List.of(new CheckoutItemRequest(p.getId(), 1)));
    assertTrue(um.precisaUf()); assertEquals(0, BigDecimal.TEN.compareTo(um.faltaFreteGratis()));
    assertEquals(0, pedidos.cotar(null, null, List.of(new CheckoutItemRequest(p.getId(), 2))).faltaFreteGratis().signum());
    p.setTipo(Produto.Tipo.DIGITAL); produtos.saveAndFlush(p);
    assertNull(pedidos.cotar(null, null, List.of(new CheckoutItemRequest(p.getId(), 1))).faltaFreteGratis());
  }

  @Test void refusedCampaignCouponDoesNotBreakTheQuote() {
    var p = produto("Qwixo barato demais", "Alfa", "49.90", null, null); var agora = LocalDateTime.now();
    cupons.criar(new CupomCampanhaService.Formulario("QWIXOMIN", "Teste", CupomCampanha.Tipo.PERCENTUAL, BigDecimal.TEN, new BigDecimal("50"), null,
        agora.minusHours(1), agora.plusDays(1), null, 1, false, true), "admin@test");
    new org.springframework.transaction.support.TransactionTemplate(transacoes).executeWithoutResult(status -> {
      var c = pedidos.cotar(ana.getEmail(), "QWIXOMIN", List.of(new CheckoutItemRequest(p.getId(), 1)));
      assertTrue(c.cupomErro().contains("exige"));
      assertFalse(status.isRollbackOnly());
    });
  }

  @Test void onlyPublishedCouponsAreListed() throws Exception {
    var agora = LocalDateTime.now();
    for (var c : List.of(List.of("QWIXOVER", true, 1), List.of("QWIXOOCULTO", false, 1), List.of("QWIXOFUTURO", true, -1)))
      cupons.criar(new CupomCampanhaService.Formulario((String) c.get(0), "Teste", CupomCampanha.Tipo.PERCENTUAL, BigDecimal.TEN, null, null,
          agora.minusHours((int) c.get(2)), agora.plusDays(1), null, 1, false, (boolean) c.get(1)), "admin@test");
    var codigos = cupons.divulgados(null).stream().map(CupomCampanhaService.Divulgado::codigo).filter(c -> c.startsWith("QWIXO")).toList();
    assertEquals(List.of("QWIXOVER"), codigos);
    mvc.perform(get("/api/store/coupons")).andExpect(status().isOk());
    mvc.perform(get("/ofertas")).andExpect(status().isOk());
  }
}
