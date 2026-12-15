package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import com.paulo.ecommerce.service.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class PostagemIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService pedidos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired ExpedicaoService envio;
  @Autowired PostagemService postagem;
  @Autowired MockMvc mvc;

  private Pedido pago(LocalDateTime pagoEm) {
    var u = new Usuario(); u.setNome("Cliente postagem"); u.setEmail("post-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); TestCpf.titular(u); usuarios.saveAndFlush(u);
    var p = new Produto(); p.setNome("Teclado"); p.setPreco(BigDecimal.TEN); p.setEstoque(5); produtos.saveAndFlush(p);
    var f = new CheckoutForm(); f.setNomeDestinatario(u.getNome()); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO); pg.setValor(o.getTotal());
    pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setPagoEm(pagoEm); pagamentos.saveAndFlush(pg); o.setPagamento(pg);
    pedidos.atualizarStatus(o.getId(), Pedido.Status.CONFIRMADO);
    return o;
  }

  @Test
  void deadlineCountsBusinessDaysAfterPayment() {
    var sexta = LocalDate.of(2026, 12, 18);
    var p = PostagemService.prazo(sexta, 1, LocalDate.of(2026, 12, 21));
    assertEquals(LocalDate.of(2026, 12, 21), p.postarAte(), "1 dia útil depois de sexta = segunda");
    assertEquals(PostagemService.Situacao.VENCE_HOJE, p.situacao());
    var atrasado = PostagemService.prazo(sexta, 1, LocalDate.of(2026, 12, 23));
    assertEquals(PostagemService.Situacao.ATRASADO, atrasado.situacao());
    assertEquals(2, atrasado.diasAtraso());
    assertEquals(PostagemService.Situacao.NO_PRAZO, PostagemService.prazo(sexta, 1, sexta).situacao());
  }

  @Test
  void lateOrdersShowOnDashboardAndQueueUntilShipped() throws Exception {
    var antes = postagem.resumo();
    var atrasado = pago(LocalDateTime.now().minusDays(10));
    var novo = pago(LocalDateTime.now());
    var depois = postagem.resumo();
    assertEquals(antes.atrasados() + 1, depois.atrasados());
    assertEquals(antes.total() + 2, depois.total());
    assertTrue(postagem.urgentes().stream().anyMatch(p -> p.getId().equals(atrasado.getId())));
    assertTrue(postagem.urgentes().stream().noneMatch(p -> p.getId().equals(novo.getId())));

    mvc.perform(get("/admin").with(user("admin@example.test").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(content().string(containsString("Envios atrasados")));
    mvc.perform(get("/admin/expedicao").param("urgentes", "true").with(user("admin@example.test").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(content().string(containsString(atrasado.getNumero())))
        .andExpect(content().string(containsString("ATRASADO")));
    mvc.perform(get("/admin/pedidos/" + atrasado.getId()).with(user("admin@example.test").roles("ADMIN")))
        .andExpect(status().isOk()).andExpect(content().string(containsString("Postar até")));

    envio.iniciar(atrasado.getId());
    envio.conferir(atrasado.getId(), Map.of(atrasado.getItens().get(0).getId(), 1), "operador");
    envio.enviar(atrasado.getId(), "Transportadora demo", "DEMO-9", "");
    assertEquals(antes.atrasados(), postagem.resumo().atrasados(), "enviado sai do alerta");
  }
}
