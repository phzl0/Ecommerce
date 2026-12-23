package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Repasse manual ao vendedor (marketplace, etapa 4), com o comprovante da transferência. */
@Entity
@Table(name = "vendedor_repasses")
public class VendedorRepasse {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "vendedor_id", nullable = false) public Long vendedorId;
  @Column(nullable = false, precision = 12, scale = 2) public BigDecimal valor;
  @Column(nullable = false, length = 200) public String comprovante;
  @Column(name = "pago_em", nullable = false) public LocalDateTime pagoEm = LocalDateTime.now();
  @Column(name = "pago_por", nullable = false) public String pagoPor;
}
