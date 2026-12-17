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

/** Compre junto: desconto só nos sugeridos, até a quantidade do principal, sem somar ao Pix e sem perder a margem. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc @Transactional
class CompreJuntoIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService compras;
  @Autowired CompreJuntoService combos;
  @Autowired FormaPagamentoService formas;
  @Autowired MockMvc mvc;
  Usuario ana;
  Produto mouse, mousepad, headset;

  private Produto produto(String nome, String sku, String preco, String custo) {
    var p = new Produto(); p.setNome(nome); p.setSku(sku); p.setPreco(new BigDecimal(preco)); p.setEstoque(10);
    if (custo != null) p.setCusto(new BigDecimal(custo));
    return produtos.saveAndFlush(p);
  }

  @BeforeEach void dados() {
    ana = new Usuario(); ana.setNome("Ana Teste"); ana.setEmail("combo-" + UUID.randomUUID() + "@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
    String s = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    mouse = produto("Mouse combo", "MOU-" + s, "200.00", "100.00");
    mousepad = produto("Mousepad combo", "PAD-" + s, "100.00", "40.00");
    headset = produto("Headset combo", "HEA-" + s, "300.00", null);
  }

  private List<CheckoutItemRequest> itens(Object... pares) {
    var lista = new java.util.ArrayList<CheckoutItemRequest>();
    for (int i = 0; i < pares.length; i += 2) lista.add(new CheckoutItemRequest(((Produto) pares[i]).getId(), (Integer) pares[i + 1]));
    return lista;
  }

  @Test
  void adminChoiceIsValidatedAgainstCostAndMargin() {
    var semCusto = assertThrows(IllegalArgumentException.class, () -> combos.salvar(mouse.getId(), headset.getSku(), null, 10));
    assertTrue(semCusto.getMessage().contains("custo"), semCusto.getMessage());
    // Mousepad: custo 40, margem mínima 20% → menor preço 50 → desconto máximo 50%; 60% passa do teto.
    assertThrows(IllegalArgumentException.class, () -> combos.salvar(mouse.getId(), mousepad.getSku(), null, 60));
    assertThrows(IllegalArgumentException.class, () -> combos.salvar(mouse.getId(), mouse.getSku(), null, 10));
    assertThrows(IllegalArgumentException.class, () -> combos.salvar(mouse.getId(), mousepad.getSku(), null, null));
    combos.salvar(mouse.getId(), mousepad.getSku().toLowerCase(), "", 10);
    var salvo = produtos.findById(mouse.getId()).orElseThrow();
    assertEquals(mousepad.getId(), salvo.getCompreJunto1Id());
    assertEquals(10, salvo.getCompreJuntoDesconto());
    combos.salvar(mouse.getId(), "", "", null);
    assertNull(produtos.findById(mouse.getId()).orElseThrow().getCompreJuntoDesconto());
  }

  @Test
  void discountOnlyForSuggestedUnitsUpToTheMainQuantity() {
    combos.salvar(mouse.getId(), mousepad.getSku(), null, 10);
    var sozinho = compras.cotar(ana.getEmail(), null, itens(mousepad, 1), "SP", false);
    assertEquals(0, sozinho.descontoCombo().signum());
    var cotacao = compras.cotar(ana.getEmail(), null, itens(mouse, 1, mousepad, 2), "SP", false);
    assertEquals(new BigDecimal("10.00"), cotacao.descontoCombo());
    assertEquals(new BigDecimal("390.00"), cotacao.subtotal());

    var pedido = compras.finalizarPedidoApi(ana.getEmail(), formulario(false), itens(mouse, 1, mousepad, 2), UUID.randomUUID().toString());
    assertEquals(new BigDecimal("10.00"), pedido.getDescontoCombo());
    assertEquals(0, pedido.getDescontoPix().signum());
    assertFalse(pedido.somentePix(), "Desconto do conjunto não obriga o Pix");
    var linhasPad = pedido.getItens().stream().filter(i -> i.getProduto().getId().equals(mousepad.getId())).toList();
    assertEquals(2, linhasPad.size());
    assertTrue(linhasPad.stream().anyMatch(i -> i.getQuantidade() == 1 && i.getPrecoUnitario().compareTo(new BigDecimal("90.00")) == 0));
    assertTrue(linhasPad.stream().anyMatch(i -> i.getQuantidade() == 1 && i.getPrecoUnitario().compareTo(new BigDecimal("100.00")) == 0));
    assertEquals(new BigDecimal("390.00"), pedido.getSubtotal());
  }

  @Test
  void pixAndComboDoNotStack() {
    mousepad.setPrecoPromocional(new BigDecimal("95.00")); produtos.saveAndFlush(mousepad);
    combos.salvar(mouse.getId(), mousepad.getSku(), null, 10);
    var pix = compras.cotar(ana.getEmail(), null, itens(mouse, 1, mousepad, 1), "SP", true);
    // Mousepad: Pix 95 e conjunto 90 → vale 90 nos dois meios; nada de 85,50.
    assertEquals(new BigDecimal("290.00"), pix.subtotal());
    assertEquals(0, pix.economiaPix().signum());
    var pedido = compras.finalizarPedidoApi(ana.getEmail(), formulario(true), itens(mouse, 1, mousepad, 1), UUID.randomUUID().toString());
    assertEquals(new BigDecimal("290.00"), pedido.getSubtotal());
    assertTrue(formas.opcoes(pedido).size() >= 1);
  }

  @Test
  void marginDropAfterSavingRemovesTheDiscount() {
    combos.salvar(mouse.getId(), mousepad.getSku(), null, 40);
    mousepad.setCusto(new BigDecimal("60.00")); produtos.saveAndFlush(mousepad);
    var cotacao = compras.cotar(ana.getEmail(), null, itens(mouse, 1, mousepad, 1), "SP", false);
    assertEquals(0, cotacao.descontoCombo().signum());
  }

  @Test
  void productApiShowsTheSuggestionsWithTheirComboPrice() throws Exception {
    combos.salvar(mouse.getId(), mousepad.getSku(), null, 10);
    mvc.perform(get("/api/store/products/" + mouse.getId())).andExpect(status().isOk())
        .andExpect(jsonPath("$.compreJunto.desconto").value(10))
        .andExpect(jsonPath("$.compreJunto.itens[0].id").value(mousepad.getId()))
        .andExpect(jsonPath("$.compreJunto.itens[0].precoCombo").value(90.00))
        .andExpect(jsonPath("$.compreJunto.itens[0].custo").doesNotExist());
    mvc.perform(get("/api/store/products/" + mousepad.getId())).andExpect(status().isOk())
        .andExpect(jsonPath("$.compreJunto").doesNotExist());
    mvc.perform(post("/admin/produtos/" + mouse.getId() + "/compre-junto").with(user("admin@example.test").roles("ADMIN")).with(csrf())
            .param("sku1", headset.getSku()).param("desconto", "10"))
        .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("erro"));
  }

  private CheckoutForm formulario(boolean pix) {
    var f = new CheckoutForm();
    f.setNomeDestinatario("Ana Teste"); f.setTelefoneContato("11999999999"); f.setCep("01001000"); f.setLogradouro("Rua Um");
    f.setNumero("10"); f.setBairro("Centro"); f.setCidade("São Paulo"); f.setUf("SP"); f.setPix(pix);
    return f;
  }
}
