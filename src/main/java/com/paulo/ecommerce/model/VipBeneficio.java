package com.paulo.ecommerce.model;

import jakarta.persistence.*;

/** Benefício mostrado na tabela VIP de 0 a 15 a partir do nível mínimo. Só exibição: ver V49. */
@Entity
@Table(name="vip_beneficios")
public class VipBeneficio {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
  @Column(nullable=false, length=80) public String nome;
  @Column(length=200) public String descricao;
  @Column(name="vip_minimo", nullable=false) public int vipMinimo;
  public boolean exemplo = true;
  public boolean ativo = true;
  public int ordem;
}
