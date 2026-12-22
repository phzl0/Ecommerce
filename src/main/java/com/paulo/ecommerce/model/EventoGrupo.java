package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Grupo da Missão da Comunidade (V61). Aberto = aceita quem pede "entrar num grupo" sem código. */
@Entity
@Table(name = "evento_grupos")
public class EventoGrupo {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;
  @Column(nullable = false) public Long eventoId;
  @Column(nullable = false, length = 40) public String nome;
  @Column(nullable = false, length = 12, unique = true) public String codigo;
  @Column(nullable = false) public Long criadorId;
  @Column(nullable = false) public boolean aberto;
  @Column(nullable = false) public LocalDateTime criadoEm;
}
