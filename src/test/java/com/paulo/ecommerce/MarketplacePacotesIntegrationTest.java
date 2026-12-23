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
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/** Marketplace, etapa 3: um pacote e um frete por vendedor; o pedido só vira Enviado quando todos saíram. */
@SpringBootTest @AutoConfigureMockMvc
class MarketplacePacotesIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired UsuarioRepository usuarios;
  @Autowired VendedorService vendedorService;
  @Autowired VendedorRepository vendedores;
  @Autowired CategoriaRepository categorias;
  @Autowired ProdutoRepository produtos;
  @Autowired PedidoService pedidos;
  @Autowired PedidoRepository pedidoRepo;
  @Autowired PagamentoRepository pagamentos;
  @Autowired PedidoPacoteRepository pacotes;
  @Autowired PedidoExpedicaoRepository expedicoes;
  @Autowired ExpedicaoService envio;
  @Autowired FreteService frete;
  @Autowired PosVendaService posVenda;
  @Autowired ItemPedidoRepository itens;
  @Autowired VendedorFinanceiroService financeiro;
  @Autowired VendedorLancamentoRepository lancamentos;
  @Autowired ImpactoReembolsoService impactos;
  @Autowired PedidoReclamacaoRepository reclamacoes;

  private Produto produto(Vendedor v, Categoria c, String preco, Produto.Envio por) {
    var p = new Produto(); p.setNome("Produto " + UUID.randomUUID().toString().substring(0, 6)); p.setPreco(new BigDecimal(preco));
    p.setEstoque(10); p.setPesoKg(new BigDecimal("0.3")); p.setCategoria(c); p.setVendedor(v); p.setEnvioPor(por);
    return produtos.saveAndFlush(p);
  }

  private Pedido comprarEPagar(Usuario u, Produto... itens) {
    var f = new CheckoutForm(); f.setNomeDestinatario(u.getNome()); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste do Pacote"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(u.getEmail(), f, Arrays.stream(itens).map(p -> new CheckoutItemRequest(p.getId(), 1)).toList(),
        UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO); pg.setValor(o.getTotal());
    pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setPagoEm(LocalDateTime.now()); pagamentos.saveAndFlush(pg); o.setPagamento(pg);
    pedidos.atualizarStatus(o.getId(), Pedido.Status.CONFIRMADO);
    return pedidoRepo.findById(o.getId()).orElseThrow();
  }

  @Test
  void mixedOrderHasOnePackagePerSellerAndShipsWhenAllLeft() throws Exception {
    var loja = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var cat = MarketplaceTeste.categoria(categorias, "10");
    var doVendedor = produto(loja, cat, "100.00", Produto.Envio.VENDEDOR);
    var daLevel = produto(null, cat, "50.00", Produto.Envio.LEVEL);
    var cliente = MarketplaceTeste.conta(usuarios, Usuario.Role.CLIENTE);

    var o = comprarEPagar(cliente, doVendedor, daLevel);
    BigDecimal esperado = frete.cotar("SP", List.of(new FreteService.Item(doVendedor, 1)), doVendedor.getPreco()).valor()
        .add(frete.cotar("SP", List.of(new FreteService.Item(daLevel, 1)), daLevel.getPreco()).valor());
    assertEquals(0, esperado.compareTo(o.getFrete()), "um frete por pacote");
    var itemVendedor = itens.findByPedidoIdOrderByIdAsc(o.getId()).stream().filter(i -> i.getVendedor() != null).findFirst().orElseThrow();
    assertEquals(0, new BigDecimal("10.00").compareTo(itemVendedor.getComissaoPercentual()));
    assertEquals(PedidoPacote.Etapa.A_ENVIAR, pacotes.findByPedidoIdAndVendedorId(o.getId(), loja.getId()).orElseThrow().etapa);

    // A LEVEL separa só o item dela; o pedido espera o pacote do vendedor.
    var itemLevel = itens.findByPedidoIdOrderByIdAsc(o.getId()).stream().filter(ItemPedido::enviadoPelaLevel).findFirst().orElseThrow();
    envio.iniciar(o.getId());
    envio.conferir(o.getId(), Map.of(itemLevel.getId(), 1), "op@example.test");
    envio.enviar(o.getId(), "Correios", "LV123", null);
    assertEquals(Pedido.Status.CONFIRMADO, pedidoRepo.findById(o.getId()).orElseThrow().getStatus());
    assertEquals("ENVIADO", expedicoes.findById(o.getId()).orElseThrow().etapa);

    // O vendedor vê a venda com o endereço; outro vendedor não.
    var vendedor = user(loja.getUsuario().getEmail()).roles("CLIENTE");
    mvc.perform(get("/vendedor/vendas").with(vendedor)).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString(o.getNumero())))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Rua Teste do Pacote")));
    var outra = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    mvc.perform(get("/vendedor/vendas").with(user(outra.getUsuario().getEmail()).roles("CLIENTE")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(o.getNumero()))));
    mvc.perform(post("/vendedor/vendas/" + o.getId() + "/enviar").with(user(outra.getUsuario().getEmail()).roles("CLIENTE")).with(csrf())
        .param("transportadora", "Correios").param("codigo", "X1")).andExpect(flash().attribute("erro", "Pacote não encontrado."));

    mvc.perform(post("/vendedor/vendas/" + o.getId() + "/enviar").with(vendedor).with(csrf())
        .param("transportadora", "Jadlog").param("codigo", "VD999")).andExpect(status().is3xxRedirection());
    assertEquals(Pedido.Status.ENVIADO, pedidoRepo.findById(o.getId()).orElseThrow().getStatus());

    @SuppressWarnings("unchecked")
    var lista = (List<Map<String, Object>>) posVenda.acompanhar(o.getId(), cliente.getEmail()).get("pacotes");
    assertEquals(1, lista.size());
    assertEquals("VD999", lista.get(0).get("codigo"));

    pedidos.atualizarStatus(o.getId(), Pedido.Status.ENTREGUE);
    assertEquals(PedidoPacote.Etapa.ENTREGUE, pacotes.findByPedidoIdAndVendedorId(o.getId(), loja.getId()).orElseThrow().etapa);
  }

  @Test
  void sellerOnlyOrderSkipsLevelQueueAndKeepsDeliveryDates() throws Exception {
    var loja = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var cat = MarketplaceTeste.categoria(categorias, "12");
    var doVendedor = produto(loja, cat, "80.00", Produto.Envio.VENDEDOR);
    var cliente = MarketplaceTeste.conta(usuarios, Usuario.Role.CLIENTE);
    var o = comprarEPagar(cliente, doVendedor);

    assertThrows(IllegalStateException.class, () -> envio.iniciar(o.getId()), "a LEVEL não separa produto do vendedor");
    var vendas = new VendedorVendasServiceAcesso(mvc, loja);
    vendas.enviar(o.getId(), "Correios", "SO123");
    assertEquals(Pedido.Status.ENVIADO, pedidoRepo.findById(o.getId()).orElseThrow().getStatus());
    var registro = expedicoes.findById(o.getId()).orElseThrow();
    assertEquals("SO123", registro.codigo);
    pedidos.atualizarStatus(o.getId(), Pedido.Status.ENTREGUE);
    assertNotNull(posVenda.acompanhar(o.getId(), cliente.getEmail()).get("prazoDevolucaoAte"), "prazo de devolução conta da entrega");
  }

  @Test
  void deliveredSaleBecomesBalanceAfterReleaseDaysAndOwnerRegistersTransfer() throws Exception {
    var loja = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var cat = MarketplaceTeste.categoria(categorias, "10");
    var doVendedor = produto(loja, cat, "200.00", Produto.Envio.VENDEDOR);
    var cliente = MarketplaceTeste.conta(usuarios, Usuario.Role.CLIENTE);
    var o = comprarEPagar(cliente, doVendedor);
    var vendas = new VendedorVendasServiceAcesso(mvc, loja);
    vendas.enviar(o.getId(), "Correios", "FIN1");
    assertTrue(lancamentos.findTop200ByVendedorIdOrderByIdDesc(loja.getId()).isEmpty(), "nada antes da entrega");

    financeiro.definirDiasLiberacao(0, "dono@example.test");
    try {
      pedidos.atualizarStatus(o.getId(), Pedido.Status.ENTREGUE);
      var extrato = financeiro.extrato(loja);
      BigDecimal fretePacote = pacotes.findByPedidoIdAndVendedorId(o.getId(), loja.getId()).orElseThrow().frete;
      assertEquals(0, new BigDecimal("180.00").add(fretePacote).compareTo(extrato.disponivel()), "200 − 10% + frete do pacote");
      // Entregar de novo não duplica.
      financeiro.registrarVendas(pedidoRepo.findById(o.getId()).orElseThrow(), java.time.LocalDate.now());
      assertEquals(1, lancamentos.findTop200ByVendedorIdOrderByIdDesc(loja.getId()).size());

      var dono = user("dono@example.test").roles("ADMIN");
      mvc.perform(get("/admin/marketplace").with(dono)).andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString(loja.getNomeLoja())));
      mvc.perform(get("/admin/marketplace").with(user("op@example.test").roles("OPERACAO"))).andExpect(status().isForbidden());
      mvc.perform(post("/admin/marketplace/repasses").with(dono).with(csrf()).param("vendedorId", loja.getId().toString()).param("comprovante", "x"))
          .andExpect(flash().attribute("erro", org.hamcrest.Matchers.containsString("comprovante")));
      mvc.perform(post("/admin/marketplace/repasses").with(dono).with(csrf()).param("vendedorId", loja.getId().toString()).param("comprovante", "PIX-E2E-123"))
          .andExpect(status().is3xxRedirection());
      assertEquals(0, financeiro.extrato(loja).disponivel().signum());
      mvc.perform(post("/admin/marketplace/repasses").with(dono).with(csrf()).param("vendedorId", loja.getId().toString()).param("comprovante", "PIX-E2E-124"))
          .andExpect(flash().attribute("erro", "Não há saldo disponível para repassar."));
      mvc.perform(get("/vendedor/financeiro").with(user(loja.getUsuario().getEmail()).roles("CLIENTE"))).andExpect(status().isOk())
          .andExpect(content().string(org.hamcrest.Matchers.containsString("PIX-E2E-123")));
    } finally {
      financeiro.definirDiasLiberacao(7, "dono@example.test");
    }
  }

  @Test
  void refundAfterDeliveryDiscountsSellerAndSellerAnswersCustomer() throws Exception {
    var loja = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    var cat = MarketplaceTeste.categoria(categorias, "10");
    var doVendedor = produto(loja, cat, "100.00", Produto.Envio.LEVEL);
    var cliente = MarketplaceTeste.conta(usuarios, Usuario.Role.CLIENTE);
    var o = comprarEPagar(cliente, doVendedor);
    var item = itens.findByPedidoIdOrderByIdAsc(o.getId()).get(0);
    envio.iniciar(o.getId());
    envio.conferir(o.getId(), Map.of(item.getId(), 1), "op@example.test");
    envio.enviar(o.getId(), "Correios", "FULL1", null);
    assertEquals(Pedido.Status.ENVIADO, pedidoRepo.findById(o.getId()).orElseThrow().getStatus(), "Full sai com a LEVEL");
    pedidos.atualizarStatus(o.getId(), Pedido.Status.ENTREGUE);
    var venda = lancamentos.findByPedidoIdAndTipo(o.getId(), VendedorLancamento.Tipo.VENDA).get(0);
    assertEquals(0, new BigDecimal("90.00").compareTo(venda.liquido), "Full: sem frete para o vendedor");

    // Reembolso de metade do pedido: estorno de metade da venda (e da comissão).
    var pedido = pedidoRepo.findById(o.getId()).orElseThrow();
    BigDecimal metade = pedido.getTotal().divide(new BigDecimal("2"), 2, java.math.RoundingMode.HALF_UP);
    var aviso = impactos.prever(pedido, metade);
    impactos.aplicar(pedidoRepo.findById(o.getId()).orElseThrow(), metade, aviso.token());
    var estorno = lancamentos.findByPedidoIdAndTipo(o.getId(), VendedorLancamento.Tipo.ESTORNO).get(0);
    assertEquals(0, new BigDecimal("-45.00").compareTo(estorno.liquido));

    // O vendedor responde pelo painel; o cliente vê com o nome da loja. Outro vendedor não responde.
    var vendedor = user(loja.getUsuario().getEmail()).roles("CLIENTE");
    mvc.perform(get("/vendedor/reclamacoes").with(vendedor)).andExpect(status().isOk());
    mvc.perform(post("/vendedor/reclamacoes/" + o.getId() + "/responder").with(vendedor).with(csrf())
        .param("mensagem", "Olá! Já estamos verificando o seu pedido.")).andExpect(status().is3xxRedirection());
    @SuppressWarnings("unchecked")
    var conversa = (List<PosVendaService.MensagemView>) posVenda.acompanhar(o.getId(), cliente.getEmail()).get("mensagens");
    assertEquals(loja.getNomeLoja(), conversa.get(0).autor());
    var outra = MarketplaceTeste.lojaAprovada(usuarios, vendedorService, vendedores);
    mvc.perform(post("/vendedor/reclamacoes/" + o.getId() + "/responder").with(user(outra.getUsuario().getEmail()).roles("CLIENTE")).with(csrf())
        .param("mensagem", "Mensagem de outra loja")).andExpect(flash().attribute("erro", "Pedido não encontrado."));
  }

  /** Envio pelo painel, como o vendedor faria. */
  private record VendedorVendasServiceAcesso(MockMvc mvc, Vendedor loja) {
    void enviar(Long pedidoId, String transportadora, String codigo) throws Exception {
      mvc.perform(post("/vendedor/vendas/" + pedidoId + "/enviar").with(user(loja.getUsuario().getEmail()).roles("CLIENTE")).with(csrf())
          .param("transportadora", transportadora).param("codigo", codigo)).andExpect(status().is3xxRedirection());
    }
  }
}
