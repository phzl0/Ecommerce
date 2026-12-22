package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Cliente que entrou na Missão da Comunidade, sozinho ou num grupo (V61). */
@Entity
@Table(name = "evento_participantes",
    uniqueConstraints = @UniqueConstraint(columnNames = {"evento_id", "usuario_id"}))
public class EventoParticipante {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;
  @Column(nullable = false) public Long eventoId;
  @Column(nullable = false) public Long usuarioId;
  public Long grupoId;
  @Column(nullable = false) public LocalDateTime entrouEm;
}
