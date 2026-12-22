package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.io.Serializable;

/** Prêmio de uma linha de chegada da Missão da Comunidade (V64): XP e, opcionalmente, cupom ou produto. */
@Entity
@Table(name = "evento_comunidade_linhas")
@IdClass(EventoComunidadeLinha.Chave.class)
public class EventoComunidadeLinha {
  public record Chave(Long eventoId, Integer marco) implements Serializable {
    public Chave() { this(null, null); }
  }

  @Id public Long eventoId;
  @Id public Integer marco;
  @Column(nullable = false) public int xp;
  public Integer cupomPercentual;
  @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "produto_id") public Produto produto;
}
