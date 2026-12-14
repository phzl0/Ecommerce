package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Pagamento do provedor que não pôde ser aplicado ao pedido e exige conciliação manual. */
@Entity
@Table(name = "pagamento_divergencias")
public class PagamentoDivergencia {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @Column(name = "mp_payment_id", nullable = false, length = 40, unique = true)
  public String mpPaymentId;

  @Column(name = "pedido_id") public Long pedidoId;
  @Column(name = "status_provedor", length = 40) public String statusProvedor;
  @Column(precision = 10, scale = 2) public BigDecimal valor;
  @Column(length = 10) public String moeda;
  @Column(nullable = false, length = 300) public String motivo;
  @Column(nullable = false) public int ocorrencias = 1;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
  @Column(name = "ultima_ocorrencia_em", nullable = false) public LocalDateTime ultimaOcorrenciaEm;
  @Column(nullable = false) public boolean resolvida;
  @Column(name = "resolvida_em") public LocalDateTime resolvidaEm;
  @Column(name = "resolvida_por") public String resolvidaPor;
  @Column(name = "observacao_resolucao", length = 500) public String observacaoResolucao;

  public Long getId() { return id; }
  public String getMpPaymentId() { return mpPaymentId; }
  public Long getPedidoId() { return pedidoId; }
  public String getStatusProvedor() { return statusProvedor; }
  public BigDecimal getValor() { return valor; }
  public String getMoeda() { return moeda; }
  public String getMotivo() { return motivo; }
  public int getOcorrencias() { return ocorrencias; }
  public LocalDateTime getCriadoEm() { return criadoEm; }
  public LocalDateTime getUltimaOcorrenciaEm() { return ultimaOcorrenciaEm; }
  public boolean isResolvida() { return resolvida; }
}
