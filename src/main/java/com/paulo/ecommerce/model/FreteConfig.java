package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "frete_config")
public class FreteConfig {
  @Id public Short id = 1;
  @Column(name = "gratis_acima", precision = 10, scale = 2) public BigDecimal gratisAcima;
  @Column(name = "peso_padrao_kg", nullable = false, precision = 10, scale = 3) public BigDecimal pesoPadraoKg;
  @Column(name = "dias_postagem", nullable = false) public int diasPostagem;
  /** Pagamento aprovado até esta hora, em dia útil, conta no próprio dia. */
  @Column(name = "hora_corte", nullable = false) public int horaCorte = 12;

  public BigDecimal getGratisAcima() { return gratisAcima; }
  public BigDecimal getPesoPadraoKg() { return pesoPadraoKg; }
  public int getHoraCorte() { return horaCorte; }
  public int getDiasPostagem() { return diasPostagem; }
}
