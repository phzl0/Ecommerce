package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Data de chegada, número curto, troca Pix/cartão e e-mails do pós-venda. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local") @AutoConfigureMockMvc @Transactional
class PosCompraIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoRepository pedidos;
  @Autowired PedidoService compras;
  @Autowired PagamentoService pagamentos;
  @Autowired PagamentoRepository pagamentoRepo;
  @Autowired PosVendaService posVenda;
  @Autowired ExpedicaoService expedicao;
  @Autowired CupomCampanhaRepository cupons;
  @Autowired CupomCampanhaUsoRepository usos;
  @Autowired EntityManager em;
  @MockitoSpyBean EmailEnvio envio;
  @Autowired MockMvc mvc;
  Usuario ana;
  Produto teclado;

  @BeforeEach void dados() {
    ana = new Usuario(); ana.setNome("Ana Teste"); ana.setEmail("poscompra-" + UUID.randomUUID() + "@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
    teclado = new Produto(); teclado.setNome("Teclado pós-compra"); teclado.setPreco(new BigDecimal("100.00"));
    teclado.setPrecoPromocional(new BigDecimal("80.00")); teclado.setEstoque(10); produtos.saveAndFlush(teclado);
  }

  private Pedido comprar(String pagamento, String cupom) {
    var f = new CheckoutForm();
    f.setNomeDestinatario("Ana Teste"); f.setTelefoneContato("11999999999"); f.setCep("01001000"); f.setLogradouro("Rua Um");
    f.setNumero("10"); f.setBairro("Centro"); f.setCidade("São Paulo"); f.setUf("SP"); f.setPix("pix".equals(pagamento)); f.setCupom(cupom);
    return compras.finalizarPedidoApi(ana.getEmail(), f, List.of(new CheckoutItemRequest(teclado.getId(), 2)), UUID.randomUUID().toString());
  }

  private static void igual(String esperado, BigDecimal valor) {
    assertEquals(0, new BigDecimal(esperado).compareTo(valor), () -> "valor " + valor);
  }

  private org.springframework.test.web.servlet.ResultActions pagar(Pedido p, String email, String corpo) throws Exception {
    return mvc.perform(post("/api/account/orders/" + p.getId() + "/payment").with(user(email).roles("CLIENTE")).with(csrf())
        .contentType(MediaType.APPLICATION_JSON).content(corpo));
  }

  @Test void arrivalIsShownAsDates() {
    var hoje = LocalDate.of(2026, 12, 16); // quarta
    assertEquals("Chega entre 17 e 22 de dezembro", EstimativaEntrega.texto(hoje, 1, 4, hoje));
    assertEquals("Chega até 22 de dezembro", EstimativaEntrega.texto(hoje, 1, 4, LocalDate.of(2026, 12, 18)));
    assertEquals("Chega entre 30 de dezembro e 5 de janeiro", EstimativaEntrega.texto(LocalDate.of(2026, 12, 28), 2, 5, hoje));
    assertEquals("Chega amanhã", EstimativaEntrega.texto(hoje, 1, 1, hoje));
    assertNull(EstimativaEntrega.texto(hoje, 1, 2, LocalDate.of(2026, 12, 21)), "prazo vencido não promete data");
    assertEquals("Com o pagamento aprovado até hoje às 12h.", EstimativaEntrega.antesDoPagamento(1, 4, 12, hoje.atTime(9, 0)).condicao());
    assertEquals("Com o pagamento aprovado até amanhã às 12h.", EstimativaEntrega.antesDoPagamento(1, 4, 12, hoje.atTime(12, 0)).condicao());
    assertEquals("Com o pagamento aprovado até dia 21/12 às 12h.", EstimativaEntrega.antesDoPagamento(1, 4, 12, LocalDateTime.of(2026, 12, 18, 15, 0)).condicao());
    assertNull(EstimativaEntrega.antesDoPagamento(null, null, 12, hoje.atStartOfDay()));
  }

  @Test void orderHasAShortNumberAndAMainSentence() throws Exception {
    var p = comprar("pix", null);
    assertTrue(p.getNumero().matches("LC-[2-9A-HJKMNP-Z]{8}"), p.getNumero());
    mvc.perform(get("/api/account/orders/" + p.getId()).with(user(ana.getEmail()).roles("CLIENTE"))).andExpect(status().isOk())
        .andExpect(jsonPath("$.situacao.titulo").value("Aguardando pagamento")).andExpect(jsonPath("$.entrega.chegada").isNotEmpty())
        .andExpect(jsonPath("$.formasPagamento.length()").value(2)).andExpect(jsonPath("$.xpGanho").isEmpty());
    pagamentos.simularAprovacao(p.getId());
    mvc.perform(get("/api/account/orders/" + p.getId()).with(user(ana.getEmail()).roles("CLIENTE")))
        .andExpect(jsonPath("$.situacao.titulo").value(org.hamcrest.Matchers.startsWith("Chega ")))
        .andExpect(jsonPath("$.entrega").isEmpty()).andExpect(jsonPath("$.formasPagamento.length()").value(0))
        .andExpect(jsonPath("$.xpGanho").value(org.hamcrest.Matchers.greaterThan(0)));
    mvc.perform(get("/api/account/orders").with(user(ana.getEmail()).roles("CLIENTE")))
        .andExpect(jsonPath("$[0].situacao.titulo").value(org.hamcrest.Matchers.startsWith("Chega ")));
  }

  @Test void switchingPaymentUsesThePricesOfThePurchase() throws Exception {
    var p = comprar("pix", null);
    var frete = p.getFrete();
    igual("160.00", p.getSubtotal()); igual("40.00", p.getDescontoPix());
    teclado.setPreco(new BigDecimal("500.00")); teclado.setPrecoPromocional(null); produtos.saveAndFlush(teclado);
    var pg = new Pagamento(); pg.setPedido(p); pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setValor(p.getTotal());
    pg.setMpPreferenceId("pref-antiga"); pg.setCheckoutUrl("https://example.test/antigo"); pagamentoRepo.saveAndFlush(pg);

    pagar(p, ana.getEmail(), "{\"pagamento\":\"cartao\"}").andExpect(status().isOk());
    igual("200.00", p.getSubtotal()); igual("0", p.getDescontoPix()); assertEquals(0, p.getTotal().compareTo(frete.add(new BigDecimal("200"))));
    assertFalse(p.somentePix()); assertNull(pg.getCheckoutUrl(), "o link antigo tem o valor antigo"); assertNull(pg.getMpPreferenceId());
    assertEquals(0, pg.getValor().compareTo(p.getTotal())); assertEquals(Pagamento.MetodoPagamento.CARTAO_CREDITO, pg.getMetodo());

    pagar(p, ana.getEmail(), "{}").andExpect(status().isOk());
    igual("200.00", p.getSubtotal());
    pagar(p, ana.getEmail(), "{\"pagamento\":\"pix\"}").andExpect(status().isOk());
    igual("160.00", p.getSubtotal()); igual("40.00", p.getDescontoPix()); assertTrue(p.somentePix());
  }

  @Test void switchingIsRefusedForOthersExpiredAndPaidOrders() throws Exception {
    var p = comprar("pix", null);
    pagar(p, "outra@example.test", "{\"pagamento\":\"cartao\"}").andExpect(status().isForbidden());
    p.setDataPedido(LocalDateTime.now().minusHours(25));
    assertThrows(IllegalStateException.class, () -> pagamentos.trocarForma(p.getId(), Pagamento.MetodoPagamento.CARTAO_CREDITO));
    p.setDataPedido(LocalDateTime.now());
    pagamentos.simularAprovacao(p.getId());
    assertThrows(IllegalStateException.class, () -> pagamentos.trocarForma(p.getId(), Pagamento.MetodoPagamento.CARTAO_CREDITO));
    igual("160.00", p.getSubtotal());
  }

  @Test void couponIsRecalculatedOrBlocksTheSwitch() {
    var c = new CupomCampanha(); c.codigo = "TROCA10"; c.descricao = "Dez por cento"; c.tipo = CupomCampanha.Tipo.PERCENTUAL; c.valor = BigDecimal.TEN;
    c.pedidoMinimo = BigDecimal.ZERO; c.inicioEm = LocalDateTime.now().minusDays(1); c.fimEm = LocalDateTime.now().plusDays(1);
    c.limitePorCliente = 5; c.ativo = true; c.criadoEm = LocalDateTime.now(); c.criadoPor = "teste"; cupons.saveAndFlush(c);
    var p = comprar("cartao", "TROCA10");
    igual("20.00", p.getDesconto());
    pagamentos.trocarForma(p.getId(), Pagamento.MetodoPagamento.PIX);
    igual("16.00", p.getDesconto()); igual("16.00", usos.findByPedidoId(p.getId()).orElseThrow().desconto);
    assertEquals(0, p.getTotal().compareTo(new BigDecimal("144.00").add(p.getFrete())));
    pagamentos.trocarForma(p.getId(), Pagamento.MetodoPagamento.CARTAO_CREDITO);
    c.pedidoMinimo = new BigDecimal("180.00"); cupons.saveAndFlush(c);
    var erro = assertThrows(IllegalStateException.class, () -> pagamentos.trocarForma(p.getId(), Pagamento.MetodoPagamento.PIX));
    assertTrue(erro.getMessage().contains("mínimo do seu cupom")); igual("200.00", p.getSubtotal());
  }

  /** Os e-mails só saem depois do commit; aqui eles são disparados à mão para não gravar dados. */
  @Test void afterSalesAnswersAreEmailedOnce() {
    var p = comprar("pix", null);
    pagamentos.simularAprovacao(p.getId());
    em.flush(); em.refresh(p);
    expedicao.iniciar(p.getId());
    var enviada = enviar(p);
    Long d = posVenda.solicitar(p.getId(), ana.getEmail(), enviada, 1, "DEVOLUCAO", "Me arrependi da compra", "devolucao-1");
    posVenda.mensagemAdmin(p.getId(), "loja", "Anotação interna", "interna-01", false);
    posVenda.mensagemAdmin(p.getId(), "loja", "Olá! Já estamos vendo.", "publica-01", true);
    posVenda.mensagemAdmin(p.getId(), "loja", "Olá! Já estamos vendo.", "publica-01", true);
    posVenda.informarPostagem(p.getId(), d, "AB123456", LocalDate.now().plusDays(10), "Pode postar em qualquer agência.", "loja");
    // O envio é assíncrono: o espião fica por trás do proxy do Spring.
    EmailEnvio alvo = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(envio);
    var emails = new java.util.concurrent.CopyOnWriteArrayList<EmailMensagem>();
    Mockito.doAnswer(chamada -> emails.add(chamada.getArgument(0))).when(alvo).enviar(any());
    // Dispara o que ficou agendado para depois do commit, sem gravar os dados do teste.
    for (var s : List.copyOf(org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations()))
      if (s.getClass().getName().contains("EmailService")) s.afterCommit();
    Mockito.verify(alvo, Mockito.after(1000).atLeastOnce()).enviar(any());
    assertEquals(1, emails.stream().filter(e -> e.assunto().startsWith("Nova resposta no atendimento")).count());
    assertTrue(emails.stream().noneMatch(e -> e.html().contains("Anotação interna")));
    assertEquals(1, emails.stream().filter(e -> e.assunto().startsWith("Recebemos seu pedido de devolução")).count());
    var codigo = emails.stream().filter(e -> e.assunto().contains("devolução") && e.html().contains("AB123456")).toList();
    assertEquals(1, codigo.size()); assertTrue(codigo.get(0).html().contains("Pode postar em qualquer agência."));
    assertEquals(0, emails.stream().filter(e -> e.assunto().startsWith("Sua devolução foi aprovada")).count(), "um e-mail só, já com o código");
  }

  private Long enviar(Pedido p) {
    var envioPedido = em.find(PedidoExpedicao.class, p.getId());
    envioPedido.etapa = "ENVIADO"; envioPedido.enviadoEm = LocalDateTime.now(); envioPedido.transportadora = "Demo"; envioPedido.codigo = "X1";
    p.setStatus(Pedido.Status.ENVIADO); em.flush();
    return p.getItens().get(0).getId();
  }
}
