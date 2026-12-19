package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mercadopago.resources.payment.Payment;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.PagamentoRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class PaymentRegressionTest {
  @Test
  void checksAmountAndPreservesApprovedAndRefundedStates() throws Exception {
    var repo = mock(PagamentoRepository.class);
    var orders = mock(PedidoService.class);
    var passes = mock(PasseService.class);
    var service = spy(new PagamentoService(repo, orders, mock(EmailService.class), passes,
        mock(EventoSemanalService.class), new org.springframework.mock.env.MockEnvironment()));
    var impact = mock(ImpactoReembolsoService.class);
    ReflectionTestUtils.setField(service, "impactosReembolso", impact);
    var vip = mock(FidelidadeService.class);
    ReflectionTestUtils.setField(service, "fidelidade", vip);
    ReflectionTestUtils.setField(service, "paymentsEnabled", true);
    ReflectionTestUtils.setField(service, "collectorId", "123");
    var order = new Pedido();
    order.setId(10L);
    order.setTotal(new BigDecimal("124.90"));
    order.setSubtotal(new BigDecimal("100"));
    var user = new Usuario();
    user.setEmail("a@example.test");
    order.setUsuario(user);
    var payment = new Pagamento();
    payment.setPedido(order);
    order.setPagamento(payment);
    when(orders.bloquearPedidoParaConciliacao(10L)).thenReturn(order);
    when(repo.findByPedidoId(10L)).thenReturn(Optional.of(payment));
    var mp = mock(Payment.class);
    when(mp.getExternalReference()).thenReturn("10");
    when(mp.getCurrencyId()).thenReturn("BRL");
    when(mp.getCollectorId()).thenReturn(123L);
    when(mp.isLiveMode()).thenReturn(false);
    when(mp.getStatus()).thenReturn("approved");
    when(mp.getTransactionAmount()).thenReturn(new BigDecimal("100"));
    doReturn(mp).when(service).consultarPagamento(1L);
    assertThrows(
        com.paulo.ecommerce.exception.PagamentoDivergenteException.class,
        () -> service.processarWebhook("1", "payment"));
    verifyNoInteractions(passes);
    when(mp.getTransactionAmount()).thenReturn(new BigDecimal("124.90"));
    service.processarWebhook("1", "payment");
    service.processarWebhook("1", "payment");
    verify(passes, times(1))
        .registrarXpCompraAprovada("a@example.test", 10L, new BigDecimal("100"));
    assertEquals(Pagamento.StatusPagamento.APROVADO, payment.getStatus());

    var aviso=new ImpactoReembolsoService.Aviso(order.getTotal(),10,100,java.util.List.of(),false,"Aviso","token");
    when(impact.prever(order,order.getTotal())).thenReturn(aviso);
    when(mp.getStatus()).thenReturn("refunded");
    service.processarWebhook("1", "payment");
    service.processarWebhook("1", "payment");
    for (String staleStatus : java.util.List.of("rejected", "cancelled")) {
      when(mp.getStatus()).thenReturn(staleStatus);
      service.processarWebhook("1", "payment");
      assertEquals(Pagamento.StatusPagamento.REEMBOLSADO, payment.getStatus());
    }
    verify(impact,times(1)).aplicar(order,order.getTotal(),"token");
    assertEquals(order.getTotal(),order.getValorReembolsado());
    verify(vip).compra(order);

  }
}
