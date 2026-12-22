package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;

import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.PagamentoService;
import com.paulo.ecommerce.service.PedidoService;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** E-mail de pagamento aprovado: montado depois do commit, já com o XP e os pontos VIP que o pedido rendeu. */
@SpringBootTest(properties = {"app.local-demo-enabled=true", "app.payments.enabled=false"})
@ActiveProfiles("local")
class EmailGanhosIntegrationTest {
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired PedidoService compras;
  @Autowired PagamentoService pagamentos;
  @MockitoSpyBean EmailEnvio envio;

  @Test
  void approvedPaymentEmailShowsTheXpAndVipGains() throws Exception {
    // O espião é preparado antes de qualquer envio (os e-mails saem em outra thread).
    EmailEnvio alvo = org.springframework.test.util.AopTestUtils.getUltimateTargetObject(envio);
    var emails = new java.util.concurrent.CopyOnWriteArrayList<EmailMensagem>();
    Mockito.doAnswer(chamada -> emails.add(chamada.getArgument(0))).when(alvo).enviar(any());
    var ana = new Usuario(); ana.setNome("Ana Ganhos"); ana.setEmail("ganhos-" + UUID.randomUUID() + "@example.test"); ana.setSenha("hashed-test");
    ana.setRole(Usuario.Role.CLIENTE); TestCpf.titular(ana); usuarios.saveAndFlush(ana);
    var mouse = new Produto(); mouse.setNome("Mouse dos ganhos"); mouse.setPreco(new BigDecimal("150.00")); mouse.setEstoque(5);
    produtos.saveAndFlush(mouse);
    var f = new CheckoutForm();
    f.setNomeDestinatario("Ana Ganhos"); f.setTelefoneContato("11999999999"); f.setCep("01001000"); f.setLogradouro("Rua Um");
    f.setNumero("10"); f.setBairro("Centro"); f.setCidade("São Paulo"); f.setUf("SP"); f.setPix(true);
    var pedido = compras.finalizarPedidoApi(ana.getEmail(), f, List.of(new CheckoutItemRequest(mouse.getId(), 1)), UUID.randomUUID().toString());

    pagamentos.simularAprovacao(pedido.getId());

    for (int i = 0; i < 50 && emails.stream().noneMatch(e -> e.assunto().startsWith("Pagamento aprovado")); i++) Thread.sleep(100);
    var aprovado = emails.stream().filter(e -> e.assunto().startsWith("Pagamento aprovado")).toList();
    assertEquals(1, aprovado.size(), () -> "assuntos: " + emails.stream().map(EmailMensagem::assunto).toList());
    String html = aprovado.get(0).html();
    // R$ 150 de produtos: 750.000 XP de compra (5.000 XP por real) e os pontos VIP da compra.
    assertTrue(html.contains("+750.000"), html);
    assertTrue(html.contains("XP NO PASSE"));
    assertTrue(html.contains("PONTOS VIP"));
    assertTrue(html.contains("Ver meu PassLevel"));
  }
}
