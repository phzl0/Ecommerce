package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Linha do extrato do vendedor (marketplace, etapa 4). Venda soma, estorno subtrai; o repasse fecha as linhas. */
@Entity
@Table(name = "vendedor_lancamentos")
public class VendedorLancamento {
  public enum Tipo { VENDA, ESTORNO }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "vendedor_id", nullable = false) public Long vendedorId;
  @Column(name = "pedido_id") public Long pedidoId;
  @Column(name = "item_pedido_id") public Long itemPedidoId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 10) public Tipo tipo;
  @Column(nullable = false, length = 200) public String descricao;
  @Column(nullable = false, precision = 12, scale = 2) public BigDecimal bruto;
  @Column(nullable = false, precision = 12, scale = 2) public BigDecimal comissao;
  @Column(nullable = false, precision = 12, scale = 2) public BigDecimal frete;
  @Column(nullable = false, precision = 12, scale = 2) public BigDecimal liquido;
  @Column(name = "liberar_em", nullable = false) public LocalDate liberarEm;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm = LocalDateTime.now();
  @Column(name = "repasse_id") public Long repasseId;
}
