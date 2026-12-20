package com.paulo.ecommerce.model;

import jakarta.persistence.*;

@Entity
@Table(name="vip_niveis")
public class VipNivel {
  @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
  @Column(nullable=false, length=80) public String nome;
  public long pontos;
  @Column(nullable=false, length=120) public String premio;
  @ManyToOne public Produto produto;
  public boolean ativo = true;
  /** VIP 1 a 15 (o 0 é o começo, sem linha). Sem número, o nível fica fora da escada. */
  public Integer numero;
  /** Selo que o nível dá no perfil: OURO, DIAMANTE, ESMERALDA ou RUBI. */
  @Column(length=20) public String selo;

  public static final java.util.List<String> SELOS = java.util.List.of("OURO", "DIAMANTE", "ESMERALDA", "RUBI");
}
