package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "frete_regioes")
public class FreteRegiao {
  @Id @Column(length = 20) public String regiao;
  @Column(nullable = false, length = 40) public String nome;
  @Column(name = "valor_ate_1kg", nullable = false, precision = 10, scale = 2) public BigDecimal valorAte1kg;
  @Column(name = "valor_kg_adicional", nullable = false, precision = 10, scale = 2) public BigDecimal valorKgAdicional;
  @Column(name = "prazo_min_dias", nullable = false) public int prazoMinDias;
  @Column(name = "prazo_max_dias", nullable = false) public int prazoMaxDias;
  @Column(name = "atualizado_em") public LocalDateTime atualizadoEm;
  @Column(name = "atualizado_por") public String atualizadoPor;

  public FreteRegiao() {}

  public FreteRegiao(String regiao, String nome, String ate1kg, String kgAdicional, int min, int max) {
    this.regiao = regiao; this.nome = nome; this.valorAte1kg = new BigDecimal(ate1kg);
    this.valorKgAdicional = new BigDecimal(kgAdicional); this.prazoMinDias = min; this.prazoMaxDias = max;
  }

  public String getRegiao() { return regiao; }
  public String getNome() { return nome; }
  public BigDecimal getValorAte1kg() { return valorAte1kg; }
  public BigDecimal getValorKgAdicional() { return valorKgAdicional; }
  public int getPrazoMinDias() { return prazoMinDias; }
  public int getPrazoMaxDias() { return prazoMaxDias; }
  public LocalDateTime getAtualizadoEm() { return atualizadoEm; }
  public String getAtualizadoPor() { return atualizadoPor; }
}
