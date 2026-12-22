package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Curtida e avaliação de um cliente sobre um evento (uma por cliente e evento, V60). */
@Entity
@Table(name = "evento_opinioes",
    uniqueConstraints = @UniqueConstraint(columnNames = {"evento_id", "usuario_id"}))
public class EventoOpiniao {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @Column(nullable = false) public Long eventoId;
  @Column(nullable = false) public Long usuarioId;
  @Column(nullable = false) public boolean curtiu;
  public Short nota;
  @Column(length = 500) public String comentario;
  /** Comentário ocultado pelo admin (V63): sai da lista pública; a nota continua na média. */
  @Column(nullable = false) public boolean oculta;
  @Column(nullable = false) public LocalDateTime criadoEm;
  @Column(nullable = false) public LocalDateTime atualizadoEm;
}
