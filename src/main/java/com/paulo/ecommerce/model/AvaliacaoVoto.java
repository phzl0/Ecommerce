package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Um cliente marcou a avaliação de outro como útil. */
@Entity
@Table(name = "avaliacao_votos", uniqueConstraints = @UniqueConstraint(columnNames = {"avaliacao_id", "usuario_id"}))
public class AvaliacaoVoto {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "avaliacao_id", nullable = false) public Long avaliacaoId;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
}
