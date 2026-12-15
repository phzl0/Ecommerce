package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.paulo.ecommerce.TestCpf;
import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PagamentoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import com.paulo.ecommerce.service.email.EmailEnvio;
import com.paulo.ecommerce.service.email.EmailMensagem;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class EmailServiceTest {
  @Autowired EmailService emails;
  @Autowired PedidoService pedidos;
  @Autowired ExpedicaoService expedicao;
  @Autowired UsuarioRepository usuarios;
  @Autowired ProdutoRepository produtos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired PlatformTransactionManager tx;
  @MockitoBean EmailEnvio envio;

  private void seguro(EmailMensagem m) {
    assertTrue(m.html().contains("LEVEL"), "marca");
    assertTrue(m.html().contains("nunca pede senha"), "aviso de segurança no HTML");
    assertTrue(m.texto().contains("nunca pede senha"), "aviso de segurança no texto");
    assertFalse(m.html().contains("MinhaLoja"));
    assertFalse(m.html().contains("<script"), "nada executável");
  }

  @Test
  void storeAlertGoesToSupportAddressAndEscapesProductName() {
    Object antes = org.springframework.test.util.ReflectionTestUtils.getField(emails, "emailAtendimento");
    try {
      org.springframework.test.util.ReflectionTestUtils.setField(emails, "emailAtendimento", "");
      assertNull(emails.alertaLoja("t", "m", "b", "/admin"), "sem e-mail de atendimento não envia");
      org.springframework.test.util.ReflectionTestUtils.setField(emails, "emailAtendimento", "loja@example.test");
      var m = emails.alertaLoja("Códigos acabando: <b>Gift</b>", "Restam 2 código(s) de <b>Gift</b>.",
          "Importar códigos", "/admin/digitais?produtoId=7");
      assertEquals("loja@example.test", m.para());
      assertTrue(m.assunto().startsWith("[Alerta da loja]"));
      assertFalse(m.html().contains("<b>Gift</b>"));
      assertTrue(m.html().contains("/admin/digitais?produtoId=7"));
    } finally {
      org.springframework.test.util.ReflectionTestUtils.setField(emails, "emailAtendimento", antes);
    }
  }

  @Test
  void accountEmailsAreBrandedEscapedAndMasked() {
    var u = new Usuario();
    u.setNome("<script>alert(1)</script> Hacker");
    u.setEmail("cliente.teste@example.test");
    var m = emails.boasVindas(u);
    seguro(m);
    assertTrue(m.html().contains("&lt;script&gt;"), "nome escapado");
    assertTrue(m.html().contains("c***e@example.test"), "destinatário mascarado");
    assertFalse(m.html().contains("cliente.teste@example.test"), "endereço completo não aparece");

    var reset = emails.recuperacaoSenha("cliente.teste@example.test", "TOKEN-ABC");
    seguro(reset);
    assertTrue(reset.html().contains("http://localhost:8080/redefinir-senha#token=TOKEN-ABC"));
    assertTrue(reset.html().contains("15 minutos"));
    assertTrue(reset.texto().contains("Se não foi você"));

    var alterada = emails.senhaAlterada(u);
    seguro(alterada);
    assertEquals("Sua senha foi alterada", alterada.assunto());
  }

  @Test
  void orderEmailsFollowTheOrderJourney() {
    var pedido = new TransactionTemplate(tx).execute(s -> {
      var u = new Usuario();
      u.setNome("Paula Cliente");
      u.setEmail("email-jornada-" + UUID.randomUUID() + "@example.test");
      u.setSenha("hashed-test");
      TestCpf.titular(u);
      usuarios.saveAndFlush(u);
      var p = new Produto();
      p.setNome("Mouse Gamer <b>RGB</b>");
      p.setPreco(new BigDecimal("120.00"));
      p.setEstoque(5);
      produtos.saveAndFlush(p);
      var f = new CheckoutForm();
      f.setNomeDestinatario("Paula"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
      f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
      return pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    });
    // O e-mail de pedido recebido saiu depois do commit, uma vez.
    verify(envio, timeout(2000).times(1)).enviar(argThat(m -> m.assunto().startsWith("Recebemos seu pedido")));

    new TransactionTemplate(tx).executeWithoutResult(s -> {
      var o = pedidos.buscarPorId(pedido.getId());
      var recebido = emails.pedidoRecebido(o);
      seguro(recebido);
      assertTrue(recebido.html().contains("Olá, Paula!"));
      assertTrue(recebido.html().contains("Mouse Gamer &lt;b&gt;RGB&lt;/b&gt;"), "nome do produto escapado");
      assertTrue(recebido.html().contains("R$"));
      assertTrue(recebido.html().contains("24 horas"));
      assertTrue(recebido.html().contains("dias úteis após a aprovação do pagamento"), "prazo de entrega");
      assertTrue(recebido.html().contains("/pedidos/" + o.getId()));

      var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO);
      pg.setValor(o.getTotal()); pg.setMetodo(Pagamento.MetodoPagamento.PIX); pagamentos.saveAndFlush(pg); o.setPagamento(pg);
      pedidos.atualizarStatus(o.getId(), Pedido.Status.CONFIRMADO);
      var confirmado = emails.atualizacaoStatus(o);
      assertTrue(confirmado.assunto().startsWith("Pagamento aprovado"));
      assertFalse(confirmado.html().contains("CONFIRMADO"), "status traduzido, não o código interno");

      expedicao.iniciar(o.getId());
      expedicao.conferir(o.getId(), Map.of(o.getItens().get(0).getId(), 1), "operador");
      expedicao.enviar(o.getId(), "Transportadora Demo", "BR123456789", null);
      var enviado = emails.atualizacaoStatus(pedidos.buscarPorId(o.getId()));
      assertTrue(enviado.html().contains("BR123456789"));
      assertTrue(enviado.html().contains("Recebi o pedido"));
      assertTrue(enviado.texto().contains("Transportadora Demo"));

      pedidos.atualizarStatusOperacional(o.getId(), Pedido.Status.ENTREGUE);
      var entregue = emails.atualizacaoStatus(pedidos.buscarPorId(o.getId()));
      assertTrue(entregue.html().contains("devolução por arrependimento até"));
      assertTrue(entregue.html().contains("Avaliar minha compra"));
      assertTrue(entregue.html().contains("/pedidos/" + o.getId() + "?avaliar=1"));

      var lembrete = emails.pedidoAvaliacao(pedidos.buscarPorId(o.getId()), List.of("Mouse <i>RGB</i>"), false);
      seguro(lembrete);
      assertTrue(lembrete.html().contains("Já deu para testar?"));
      assertTrue(lembrete.html().contains("Mouse &lt;i&gt;RGB&lt;/i&gt;"), "produto escapado");
      assertTrue(lembrete.html().contains("/pedidos/" + o.getId() + "?avaliar=1"));
      assertTrue(lembrete.texto().contains("Falta avaliar"));
      assertTrue(emails.pedidoAvaliacao(o, List.of("Gift card"), true).html().contains("produtos digitais"));
      s.setRollbackOnly();
    });
  }

  @Test
  void nothingIsSentWhenTheTransactionRollsBack() {
    clearInvocations(envio);
    new TransactionTemplate(tx).executeWithoutResult(s -> {
      emails.enviarRecuperacaoSenha("rollback@example.test", "TOKEN");
      s.setRollbackOnly();
    });
    verify(envio, after(300).never()).enviar(any());
  }

  @Test
  void journeyStepsMatchTheOrderType() {
    var fisico = EmailService.etapas(Pedido.Status.ENVIADO, true);
    assertEquals(4, fisico.size());
    assertTrue(fisico.get(2).atual());
    var digital = EmailService.etapas(Pedido.Status.CONFIRMADO, false);
    assertEquals("Disponível na conta", digital.get(2).nome());
    assertTrue(digital.get(2).feita());
    assertTrue(EmailService.etapas(Pedido.Status.CANCELADO, true).isEmpty());
    assertEquals("p***o@gmail.com", EmailService.mascarar("paulo@gmail.com"));
  }
}
