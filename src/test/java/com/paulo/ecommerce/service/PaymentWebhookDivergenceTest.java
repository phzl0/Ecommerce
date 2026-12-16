package com.paulo.ecommerce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.mercadopago.exceptions.MPApiException;
import com.mercadopago.net.MPResponse;
import com.mercadopago.resources.payment.Payment;
import com.paulo.ecommerce.exception.PagamentoDivergenteException;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.PagamentoRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** P0.2: pagamento confirmado que não pode ser aplicado vira divergência, não falha temporária. */
class PaymentWebhookDivergenceTest {
  private PagamentoService service;
  private PasseService passes;
  private PedidoService orders;
  private Pedido order;
  private Pagamento payment;
  private Payment mp;

  @BeforeEach
  void setUp() throws Exception {
    var repo = mock(PagamentoRepository.class);
    orders = mock(PedidoService.class);
    passes = mock(PasseService.class);
    service = spy(new PagamentoService(repo, orders, mock(EmailService.class), passes,
        mock(EventoSemanalService.class), new org.springframework.mock.env.MockEnvironment()));
    ReflectionTestUtils.setField(service, "impactosReembolso", mock(ImpactoReembolsoService.class));
    ReflectionTestUtils.setField(service, "fidelidade", mock(FidelidadeService.class));
    ReflectionTestUtils.setField(service, "paymentsEnabled", true);
    ReflectionTestUtils.setField(service, "collectorId", "123");
    order = new Pedido();
    order.setId(10L);
    order.setTotal(new BigDecimal("50.00"));
    order.setSubtotal(new BigDecimal("50.00"));
    var user = new Usuario();
    user.setEmail("a@example.test");
    order.setUsuario(user);
    payment = new Pagamento();
    payment.setPedido(order);
    order.setPagamento(payment);
    when(orders.bloquearPedidoParaConciliacao(10L)).thenReturn(order);
    when(repo.findByPedidoId(10L)).thenReturn(Optional.of(payment));
    mp = mock(Payment.class);
    when(mp.getExternalReference()).thenReturn("10");
    when(mp.getCurrencyId()).thenReturn("BRL");
    when(mp.getCollectorId()).thenReturn(123L);
    when(mp.isLiveMode()).thenReturn(false);
    when(mp.getTransactionAmount()).thenReturn(new BigDecimal("50.00"));
    when(mp.getStatus()).thenReturn("approved");
    doReturn(mp).when(service).consultarPagamento(7L);
  }

  @Test
  void approvedPaymentForCancelledOrderBecomesDivergence() {
    order.setStatus(Pedido.Status.CANCELADO);
    var e = assertThrows(PagamentoDivergenteException.class, () -> service.processarWebhook("7", "payment"));
    assertEquals("7", e.getPaymentId());
    assertEquals(10L, e.getPedidoId());
    assertEquals("approved", e.getStatusProvedor());
    assertEquals(new BigDecimal("50.00"), e.getValor());
    assertNotEquals(Pagamento.StatusPagamento.APROVADO, payment.getStatus());
    verifyNoInteractions(passes);
  }

  @Test
  void approvedPaymentAfterReservationExpiredBecomesDivergence() {
    order.setDataPedido(LocalDateTime.now().minusHours(25));
    assertThrows(PagamentoDivergenteException.class, () -> service.processarWebhook("7", "payment"));
    verifyNoInteractions(passes);
  }

  @Test
  void secondApprovedPaymentForSameOrderBecomesDivergence() {
    payment.setMpPaymentId("6");
    payment.setStatus(Pagamento.StatusPagamento.APROVADO);
    var e = assertThrows(PagamentoDivergenteException.class, () -> service.processarWebhook("7", "payment"));
    assertTrue(e.getMessage().contains("duplicidade"));
  }

  @Test
  void approvedPaymentWithoutOrderReferenceBecomesDivergence() {
    when(mp.getExternalReference()).thenReturn("not-an-order");
    var e = assertThrows(PagamentoDivergenteException.class, () -> service.processarWebhook("7", "payment"));
    assertNull(e.getPedidoId());
  }

  @Test
  void nonMonetaryMismatchIsIgnoredWithoutRetry() {
    when(mp.getStatus()).thenReturn("rejected");
    when(mp.getTransactionAmount()).thenReturn(new BigDecimal("1.00"));
    assertDoesNotThrow(() -> service.processarWebhook("7", "payment"));
    assertEquals(Pagamento.StatusPagamento.PENDENTE, payment.getStatus());
  }

  @Test
  void providerFailureStaysTemporary() throws Exception {
    doThrow(new MPApiException("indisponível", new MPResponse(500, null, "")))
        .when(service).consultarPagamento(8L);
    var e = assertThrows(IllegalStateException.class, () -> service.processarWebhook("8", "payment"));
    assertEquals(IllegalStateException.class, e.getClass());
  }
}
