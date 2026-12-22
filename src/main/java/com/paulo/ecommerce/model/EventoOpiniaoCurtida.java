package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDateTime;

/** Curtida de um cliente no comentário de outro sobre um evento (V63). Uma por cliente e comentário. */
@Entity
@Table(name = "evento_opiniao_curtidas")
@IdClass(EventoOpiniaoCurtida.Chave.class)
public class EventoOpiniaoCurtida {
  @Id @Column(name = "opiniao_id") public Long opiniaoId;
  @Id @Column(name = "usuario_id") public Long usuarioId;
  @Column(nullable = false) public LocalDateTime criadoEm;

  public record Chave(Long opiniaoId, Long usuarioId) implements Serializable {
    public Chave() { this(null, null); }
  }
}
