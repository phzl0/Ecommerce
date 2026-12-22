package com.paulo.ecommerce.model;

import jakarta.persistence.*;

@Entity
@Table(name="fidelidade_config")
public class FidelidadeConfig {
  @Id public Long id = 1L;
  @Column(nullable=false, precision=10, scale=2) public java.math.BigDecimal precoPasse = new java.math.BigDecimal("79.00");
  public int diasInatividade = 90;
  public int pontosPorReal = 100;
  public int pontosMissao = 200;
  public int pontosEvento = 2000;
  public int bonusPrimeiroPasse = 5000;
  public int bonusPasseTemporada = 1000;
}
