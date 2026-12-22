package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Recibo de um prêmio da Missão da Comunidade: marco 25, 50, 75 ou 100, ou 0 para a meta do grupo (V61). */
@Entity
@Table(name = "evento_comunidade_premios",
    uniqueConstraints = @UniqueConstraint(columnNames = {"evento_id", "usuario_id", "marco"}))
public class EventoComunidadePremio {
  public static final int MARCO_GRUPO = 0;
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;
  @Column(nullable = false) public Long eventoId;
  @Column(nullable = false) public Long usuarioId;
  @Column(nullable = false) public int marco;
  @Column(nullable = false) public int xp;
  @Column(length = 30) public String cupomCodigo;
  public Long bauItemId;
  @Column(nullable = false) public LocalDateTime criadoEm;
}
