package com.paulo.ecommerce.exception;

import java.math.BigDecimal;

/**
 * O provedor confirmou um pagamento (ou estorno) que não pode ser aplicado ao pedido. Não é falha
 * temporária: repetir a notificação não resolve, então o caso vai para conciliação manual.
 */
public class PagamentoDivergenteException extends RuntimeException {
  private final String paymentId;
  private final Long pedidoId;
  private final String statusProvedor;
  private final BigDecimal valor;
  private final String moeda;

  public PagamentoDivergenteException(
      String motivo,
      String paymentId,
      Long pedidoId,
      String statusProvedor,
      BigDecimal valor,
      String moeda) {
    super(motivo);
    this.paymentId = paymentId;
    this.pedidoId = pedidoId;
    this.statusProvedor = statusProvedor;
    this.valor = valor;
    this.moeda = moeda;
  }

  public String getPaymentId() { return paymentId; }
  public Long getPedidoId() { return pedidoId; }
  public String getStatusProvedor() { return statusProvedor; }
  public BigDecimal getValor() { return valor; }
  public String getMoeda() { return moeda; }
}
