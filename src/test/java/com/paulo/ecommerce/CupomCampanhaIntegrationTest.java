package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.CupomCampanha;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.CupomCampanhaService;
import com.paulo.ecommerce.service.PedidoService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class CupomCampanhaIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired CupomCampanhaService cupons;
  @Autowired PedidoService pedidos;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;

  private Usuario cliente(String email) {
    var u = new Usuario();
    u.setNome("Cliente cupom");
    u.setEmail(email);
    u.setSenha("hashed-test");
    TestCpf.titular(u);
    return usuarios.saveAndFlush(u);
  }

  private Produto produto(String preco) {
    var p = new Produto();
    p.setNome("Produto cupom " + UUID.randomUUID());
    p.setPreco(new BigDecimal(preco));
    p.setEstoque(50);
    p.setTipo(Produto.Tipo.FISICO);
    return produtos.saveAndFlush(p);
  }

  private CupomCampanha cupom(String codigo, CupomCampanha.Tipo tipo, String valor, String minimo,
      String maximo, Integer total, boolean primeira) {
    return cupons.criar(new CupomCampanhaService.Formulario(codigo, "Campanha de teste", tipo,
        new BigDecimal(valor), new BigDecimal(minimo), maximo == null ? null : new BigDecimal(maximo),
        LocalDateTime.now().minusHours(1), LocalDateTime.now().plusDays(1), total, 1, primeira, false), "admin@test");
  }

  private Pedido comprar(Usuario u, Produto p, int qtd, String cupom) {
    var f = new CheckoutForm();
    f.setNomeDestinatario("Cliente");f.setTelefoneContato("11999999999");f.setCep("06400000");
    f.setLogradouro("Rua Teste");f.setNumero("10");f.setBairro("Centro");f.setCidade("Barueri");f.setUf("SP");
    f.setCupom(cupom);
    return pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), qtd)),
        UUID.randomUUID().toString());
  }

  @Test
  void percentageCouponIsCappedAndAppliedOncePerCustomer() {
    cupom("BEMVINDO10", CupomCampanha.Tipo.PERCENTUAL, "10", "50", "15", null, false);
    var u = cliente("cupom-pct@example.test");
    var p = produto("100.00");

    assertEquals(0, new BigDecimal("10.00").compareTo(pedidos.cotar(u.getEmail(), "bemvindo10",
        List.of(new CheckoutItemRequest(p.getId(), 1))).desconto()));
    var pedido = comprar(u, p, 2, "bemvindo10");
    assertEquals(0, new BigDecimal("15.00").compareTo(pedido.getDesconto()), "10% de 200 limitado a 15");
    assertEquals(0, new BigDecimal("185.00").add(pedido.getFrete()).compareTo(pedido.getTotal()),
        "o desconto não incide sobre o frete");

    var erro = assertThrows(IllegalArgumentException.class, () -> comprar(u, p, 1, "BEMVINDO10"));
    assertEquals("Você já usou este cupom.", erro.getMessage());
    assertEquals("Você já usou este cupom.", pedidos.cotar(u.getEmail(), "BEMVINDO10",
        List.of(new CheckoutItemRequest(p.getId(), 1))).cupomErro());
  }

  @Test
  void minimumTotalLimitAndCancellationReleaseUse() {
    cupom("FIXO20", CupomCampanha.Tipo.VALOR, "20", "60", null, 1, false);
    var a = cliente("cupom-a@example.test");
    var b = cliente("cupom-b@example.test");
    var barato = produto("30.00");
    var caro = produto("80.00");

    var minimo = assertThrows(IllegalArgumentException.class, () -> comprar(a, barato, 1, "FIXO20"));
    assertTrue(minimo.getMessage().startsWith("Este cupom exige"));
    var pedidoA = comprar(a, caro, 1, "FIXO20");
    assertEquals(0, new BigDecimal("20.00").compareTo(pedidoA.getDesconto()));
    var limite = assertThrows(IllegalArgumentException.class, () -> comprar(b, caro, 1, "FIXO20"));
    assertEquals("Este cupom atingiu o limite de usos.", limite.getMessage());

    pedidos.atualizarStatus(pedidoA.getId(), Pedido.Status.CANCELADO);
    var pedidoB = comprar(b, caro, 1, "FIXO20");
    assertEquals(0, new BigDecimal("20.00").compareTo(pedidoB.getDesconto()));
  }

  @Test
  void firstPurchaseOnlyAndInactiveOrExpiredCoupons() {
    var primeira = cupom("PRIMEIRA", CupomCampanha.Tipo.PERCENTUAL, "5", "0", null, null, true);
    var u = cliente("cupom-primeira@example.test");
    var p = produto("40.00");
    comprar(u, p, 1, null);
    var erro = assertThrows(IllegalArgumentException.class, () -> comprar(u, p, 1, "PRIMEIRA"));
    assertEquals("Este cupom vale só para a primeira compra.", erro.getMessage());

    var novo = cliente("cupom-novo@example.test");
    cupons.alterarAtivo(primeira.getId(), false);
    assertEquals("Cupom indisponível ou expirado.", pedidos.cotar(novo.getEmail(), "PRIMEIRA",
        List.of(new CheckoutItemRequest(p.getId(), 1))).cupomErro());
    cupons.alterarAtivo(primeira.getId(), true);
    var pedido = comprar(novo, p, 1, "PRIMEIRA");
    assertEquals(0, new BigDecimal("2.00").compareTo(pedido.getDesconto()));
  }

  @Test
  void adminValidatesAndListsCoupons() throws Exception {
    var admin = user("admin-cupons@example.test").roles("ADMIN");
    mvc.perform(post("/admin/cupons").with(admin).with(csrf())
            .param("codigo", "ab").param("descricao", "Curto").param("tipo", "VALOR").param("valor", "5")
            .param("inicioEm", "2026-12-01T00:00").param("fimEm", "2026-12-31T23:59"))
        .andExpect(flash().attributeExists("erro"));
    mvc.perform(post("/admin/cupons").with(admin).with(csrf())
            .param("codigo", "natal-level").param("descricao", "Natal").param("tipo", "PERCENTUAL").param("valor", "95")
            .param("inicioEm", "2026-12-01T00:00").param("fimEm", "2026-12-31T23:59"))
        .andExpect(flash().attribute("erro", "Desconto percentual máximo: 90%."));
    mvc.perform(post("/admin/cupons").with(admin).with(csrf())
            .param("codigo", "natal-level").param("descricao", "Natal LEVEL").param("tipo", "PERCENTUAL").param("valor", "12")
            .param("inicioEm", "2026-12-01T00:00").param("fimEm", "2026-12-31T23:59").param("limiteTotal", "100"))
        .andExpect(flash().attribute("msg", "Cupom NATAL-LEVEL criado."));
    mvc.perform(get("/admin/cupons").with(admin))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("NATAL-LEVEL")));
  }
}
