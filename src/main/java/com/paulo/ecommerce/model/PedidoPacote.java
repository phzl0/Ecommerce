package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Pacote de um vendedor que envia o próprio produto (marketplace, etapa 3). */
@Entity
@Table(name = "pedido_pacotes")
public class PedidoPacote {
  public enum Etapa { A_ENVIAR, ENVIADO, ENTREGUE }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "pedido_id", nullable = false) public Long pedidoId;
  @ManyToOne(optional = false, fetch = FetchType.LAZY) @JoinColumn(name = "vendedor_id", nullable = false) public Vendedor vendedor;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12) public Etapa etapa = Etapa.A_ENVIAR;
  @Column(length = 100) public String transportadora;
  @Column(length = 80) public String codigo;
  @Column(length = 1000) public String url;
  /** Frete que o cliente pagou por este pacote; vai para o vendedor, que posta. */
  @Column(nullable = false, precision = 10, scale = 2) public java.math.BigDecimal frete = java.math.BigDecimal.ZERO;
  @Column(name = "enviado_em") public LocalDateTime enviadoEm;
  @Column(name = "entregue_em") public LocalDateTime entregueEm;
}
