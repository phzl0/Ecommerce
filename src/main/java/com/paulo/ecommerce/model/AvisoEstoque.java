package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Cliente esperando um produto (ou variação) voltar ao estoque. */
@Entity
@Table(name = "avisos_estoque", uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "produto_id"}))
public class AvisoEstoque {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(name = "produto_id", nullable = false) public Long produtoId;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
}
