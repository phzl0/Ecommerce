package com.paulo.ecommerce.model;

import jakarta.persistence.*;

/** Regras da Missão da Comunidade de um evento (V61). Valores de exemplo, ajustáveis no admin. */
@Entity
@Table(name = "evento_comunidade")
public class EventoComunidade {
  @Id public Long eventoId;
  /** Compras aprovadas da loja inteira no período para chegar a 100%. */
  @Column(nullable = false) public int metaPedidos;
  @Column(nullable = false) public int tamanhoGrupo;
  /** Compras aprovadas dos membros do grupo no período para a meta do grupo. */
  @Column(nullable = false) public int metaGrupoPedidos;
  /** XP do passe a cada marco (25%, 50%, 75% e 100%) para cada participante. */
  @Column(nullable = false) public int xpMarco;
  /** XP do passe para cada membro quando o grupo bate a meta. */
  @Column(nullable = false) public int xpGrupo;
}
