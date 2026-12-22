package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "cupons_campanha")
public class CupomCampanha {
  public enum Tipo { PERCENTUAL, VALOR }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(nullable = false, length = 30, unique = true) public String codigo;
  @Column(nullable = false, length = 160) public String descricao;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12) public Tipo tipo;
  @Column(nullable = false, precision = 10, scale = 2) public BigDecimal valor;
  @Column(name = "pedido_minimo", nullable = false, precision = 10, scale = 2) public BigDecimal pedidoMinimo = BigDecimal.ZERO;
  @Column(name = "desconto_maximo", precision = 10, scale = 2) public BigDecimal descontoMaximo;
  @Column(name = "inicio_em", nullable = false) public LocalDateTime inicioEm;
  @Column(name = "fim_em", nullable = false) public LocalDateTime fimEm;
  @Column(name = "limite_total") public Integer limiteTotal;
  @Column(name = "limite_por_cliente", nullable = false) public int limitePorCliente = 1;
  @Column(name = "apenas_primeira_compra", nullable = false) public boolean apenasPrimeiraCompra;
  @Column(nullable = false) public boolean ativo = true;
  /** Aparece na página de ofertas e na sacola; senão, só vale para quem recebeu o código. */
  @Column(nullable = false) public boolean publico;
  /** Cupom pessoal (prêmio da Missão da Comunidade, V64): só esta conta usa. Vazio = campanha comum. */
  @Column(name = "dono_id") public Long donoId;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
  @Column(name = "criado_por") public String criadoPor;

  public Long getId() { return id; }
  public String getCodigo() { return codigo; }
  public String getDescricao() { return descricao; }
  public Tipo getTipo() { return tipo; }
  public BigDecimal getValor() { return valor; }
  public BigDecimal getPedidoMinimo() { return pedidoMinimo; }
  public BigDecimal getDescontoMaximo() { return descontoMaximo; }
  public LocalDateTime getInicioEm() { return inicioEm; }
  public LocalDateTime getFimEm() { return fimEm; }
  public Integer getLimiteTotal() { return limiteTotal; }
  public int getLimitePorCliente() { return limitePorCliente; }
  public boolean isApenasPrimeiraCompra() { return apenasPrimeiraCompra; }
  public boolean isPublico() { return publico; }
  public boolean isAtivo() { return ativo; }
}
