package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.io.Serializable;

/** Produto em destaque na vitrine de um evento (V62). Só vitrine: o XP do evento vale para qualquer compra. */
@Entity
@Table(name = "evento_produtos")
@IdClass(EventoProduto.Chave.class)
public class EventoProduto {
  @Id @Column(name = "evento_id") public Long eventoId;
  @Id @Column(name = "produto_id") public Long produtoId;
  @Column(nullable = false) public int ordem;

  public record Chave(Long eventoId, Long produtoId) implements Serializable {
    public Chave() { this(null, null); }
  }
}
