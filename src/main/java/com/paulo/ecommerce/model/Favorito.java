package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "favoritos", uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "produto_id"}))
public class Favorito {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  /** Sempre o produto principal da família. */
  @Column(name = "produto_id", nullable = false) public Long produtoId;
  @Column(nullable = false) public LocalDateTime criadoEm;
}
