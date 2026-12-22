package com.paulo.ecommerce;

import static org.junit.jupiter.api.Assertions.*;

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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** Um e-mail extra de avaliação por pedido: lembrete após a entrega ou pedido de avaliação do digital. */
@SpringBootTest @Transactional
class AvaliacaoLembreteIntegrationTest {
  @Autowired AvaliacaoLembreteService lembretes;
  @Autowired AvaliacaoService avaliacoes;
  @Autowired ExpedicaoService expedicao;
  @Autowired PedidoExpedicaoRepository expedicoes;
  @Autowired PedidoService pedidos;
  @Autowired PagamentoRepository pagamentos;
  @Autowired ProdutoRepository produtos;
  @Autowired UsuarioRepository usuarios;
  @Autowired DigitalService digitais;
  @Autowired DigitalEntregaRepository entregas;

  private Usuario cliente() {
    var u = new Usuario(); u.setNome("Cliente avalia"); u.setEmail("avalia-" + UUID.randomUUID() + "@example.test");
    u.setSenha("hashed-test"); TestCpf.titular(u); return usuarios.saveAndFlush(u);
  }

  private Produto produto(Produto.Tipo tipo, int saldo) {
    var p = new Produto(); p.setNome("Produto " + UUID.randomUUID()); p.setTipo(tipo); p.setPreco(BigDecimal.TEN);
    p.setEstoque(saldo); return produtos.saveAndFlush(p);
  }

  private Pedido pago(Usuario u, Produto p) {
    var f = new CheckoutForm(); f.setNomeDestinatario("Cliente"); f.setTelefoneContato("11999999999"); f.setCep("06400000");
    f.setLogradouro("Rua Teste"); f.setNumero("10"); f.setBairro("Centro"); f.setCidade("Barueri"); f.setUf("SP");
    var o = pedidos.finalizarPedidoApi(u.getEmail(), f, List.of(new CheckoutItemRequest(p.getId(), 1)), UUID.randomUUID().toString());
    var pg = new Pagamento(); pg.setPedido(o); pg.setStatus(Pagamento.StatusPagamento.APROVADO); pg.setValor(o.getTotal());
    pg.setMetodo(Pagamento.MetodoPagamento.PIX); pg.setPagoEm(LocalDateTime.now()); pagamentos.saveAndFlush(pg); o.setPagamento(pg);
    pedidos.atualizarStatus(o.getId(), Pedido.Status.CONFIRMADO);
    return o;
  }

  private Pedido entregueHa(int dias) {
    var o = pago(cliente(), produto(Produto.Tipo.FISICO, 3));
    expedicao.iniciar(o.getId());
    expedicao.conferir(o.getId(), Map.of(o.getItens().get(0).getId(), 1), "operador");
    expedicao.enviar(o.getId(), "Transportadora", "COD-1", null);
    expedicao.entregar(o.getId());
    var e = expedicoes.findById(o.getId()).orElseThrow();
    e.entregueEm = LocalDateTime.now().minusDays(dias);
    expedicoes.saveAndFlush(e);
    return pedidos.buscarPorId(o.getId());
  }

  @Test
  void deliveredOrderGetsOneReminderOnlyWhileSomethingIsNotReviewed() {
    var recente = entregueHa(2);
    var devido = entregueHa(8);
    var antigo = entregueHa(60);
    var jaAvaliado = entregueHa(8);
    avaliacoes.avaliar(jaAvaliado.getItens().get(0).getProduto().getId(), jaAvaliado.getUsuario().getEmail(), 5, "Ótimo");

    var lista = lembretes.lembretesDevidos();
    assertTrue(lista.contains(devido.getId()));
    assertTrue(lista.contains(jaAvaliado.getId()));
    assertFalse(lista.contains(recente.getId()), "antes do prazo");
    assertFalse(lista.contains(antigo.getId()), "fora da janela: compras antigas não recebem e-mail");

    assertTrue(lembretes.enviar(devido.getId()));
    assertFalse(lembretes.enviar(devido.getId()), "um por pedido");
    assertNotNull(pedidos.buscarPorId(devido.getId()).getAvaliacaoLembradaEm());
    assertFalse(lembretes.enviar(jaAvaliado.getId()), "já avaliou tudo: não envia");
    assertFalse(lembretes.lembretesDevidos().contains(jaAvaliado.getId()), "mas fica marcado");
  }

  @Test
  void digitalOnlyOrderIsAskedForAReviewDaysAfterTheCodeIsReleased() {
    var p = produto(Produto.Tipo.DIGITAL, 0);
    digitais.importarCodigos(p.getId(), "AV-1\nAV-2", "teste");
    var o = pago(cliente(), p);
    var entrega = entregas.findByPedidoIdOrderByIdAsc(o.getId()).get(0);
    assertEquals("LIBERADO", entrega.estado);
    assertFalse(lembretes.digitaisDevidos().contains(o.getId()), "acabou de liberar");

    entrega.liberadoEm = LocalDateTime.now().minusDays(4);
    entregas.saveAndFlush(entrega);
    assertTrue(lembretes.digitaisDevidos().contains(o.getId()));
    assertTrue(lembretes.enviar(o.getId()));
    assertFalse(lembretes.digitaisDevidos().contains(o.getId()));
  }
}
