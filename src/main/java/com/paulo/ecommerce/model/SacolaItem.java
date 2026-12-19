package com.paulo.ecommerce.model;

import jakarta.persistence.*;

@Entity
@Table(name = "sacola_itens", uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "produto_id"}))
public class SacolaItem {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(name = "produto_id", nullable = false) public Long produtoId;
  @Column(nullable = false) public int quantidade;
  /** Salvo para depois: fica na lista, fora da compra. */
  @Column(nullable = false) public boolean salvo;
}
