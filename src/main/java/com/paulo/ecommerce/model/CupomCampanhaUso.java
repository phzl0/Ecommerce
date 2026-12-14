package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "cupons_campanha_usos")
public class CupomCampanhaUso {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "cupom_id", nullable = false) public Long cupomId;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(name = "pedido_id", nullable = false, unique = true) public Long pedidoId;
  @Column(nullable = false, precision = 10, scale = 2) public BigDecimal desconto;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
}
