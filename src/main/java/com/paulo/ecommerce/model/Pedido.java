package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "pedidos")
public class Pedido extends BaseEntity {
  @Column(unique = true, length = 100)
  private String checkoutKey;

  public String getCheckoutKey() {
    return checkoutKey;
  }

  public void setCheckoutKey(String value) {
    checkoutKey = value;
  }

  @Column(nullable = false)
  private boolean recompensa;
  public boolean isRecompensa() { return recompensa; }
  public void setRecompensa(boolean value) { recompensa = value; }

  @Column(nullable=false, precision=10, scale=2)
  private BigDecimal valorReembolsado = BigDecimal.ZERO;
  private Long pedidoOrigemId;
  public BigDecimal getValorReembolsado() { return valorReembolsado; }
  public void setValorReembolsado(BigDecimal valor) { valorReembolsado=valor; }
  private java.time.LocalDateTime cancelamentoSolicitadoEm;
  @Column(length=500)
  private String cancelamentoMotivo;
  public java.time.LocalDateTime getCancelamentoSolicitadoEm() { return cancelamentoSolicitadoEm; }
  public String getCancelamentoMotivo() { return cancelamentoMotivo; }
  public void setCancelamentoSolicitado(java.time.LocalDateTime quando, String motivo) { cancelamentoSolicitadoEm=quando; cancelamentoMotivo=motivo; }
  /** Lembrete (físico) ou pedido de avaliação (só digital) já tratado: um por pedido. */
  private java.time.LocalDateTime avaliacaoLembradaEm;
  public java.time.LocalDateTime getAvaliacaoLembradaEm() { return avaliacaoLembradaEm; }
  public void setAvaliacaoLembradaEm(java.time.LocalDateTime quando) { avaliacaoLembradaEm=quando; }
  public Long getPedidoOrigemId() { return pedidoOrigemId; }
  public void setPedidoOrigemId(Long valor) { pedidoOrigemId=valor; }
  public BigDecimal valorElegivel() { return valorElegivel(valorReembolsado); }
  public BigDecimal valorElegivel(BigDecimal devolvido) {
    if (total.signum()<=0) return BigDecimal.ZERO;
    return subtotal.subtract(desconto).multiply(total.subtract(devolvido).max(BigDecimal.ZERO))
        .divide(total,2,java.math.RoundingMode.DOWN);
  }
  private Long temporadaPasseId;

  @Column(nullable = false)
  private boolean passeMensal;

  public boolean isPasseMensal() {
    return passeMensal;
  }

  public void setPasseMensal(boolean value) {
    passeMensal = value;
  }

  public Long getTemporadaPasseId() {
    return temporadaPasseId;
  }

  public void setTemporadaPasseId(Long value) {
    temporadaPasseId = value;
  }

  @OneToOne(mappedBy = "pedido", cascade = CascadeType.ALL)
  private Pagamento pagamento;

  public Pagamento getPagamento() {
    return pagamento;
  }

  public void setPagamento(Pagamento p) {
    this.pagamento = p;
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 30)
  private String numero;

  @ManyToOne
  @JoinColumn(name = "usuario_id", nullable = false)
  private Usuario usuario;

  @Column(nullable = false)
  private LocalDateTime dataPedido = LocalDateTime.now();

  @Enumerated(EnumType.STRING)
  private Status status = Status.PENDENTE;

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal total;

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal subtotal = BigDecimal.ZERO;

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal frete = BigDecimal.ZERO;

  /** Previsão em dias úteis após a aprovação do pagamento (só pedidos com item físico). */
  @Column(name = "prazo_entrega_min") private Integer prazoEntregaMin;
  @Column(name = "prazo_entrega_max") private Integer prazoEntregaMax;
  /** Hora de corte em vigor na compra; null em pedidos antigos, prêmios e trocas (conta do próprio dia). */
  @Column(name = "hora_corte") private Integer horaCorte;
  public Integer getHoraCorte() { return horaCorte; }
  public void setHoraCorte(Integer hora) { horaCorte = hora; }
  public Integer getPrazoEntregaMin() { return prazoEntregaMin; }
  public Integer getPrazoEntregaMax() { return prazoEntregaMax; }
  public void setPrazoEntrega(Integer min, Integer max) { prazoEntregaMin = min; prazoEntregaMax = max; }

  @Column(nullable = false, precision = 10, scale = 2)
  private BigDecimal desconto = BigDecimal.ZERO;

  /** Economia por pagar com Pix, já descontada do subtotal. Maior que zero = pedido só aceita Pix. */
  @Column(name = "desconto_pix", nullable = false, precision = 10, scale = 2)
  private BigDecimal descontoPix = BigDecimal.ZERO;
  public BigDecimal getDescontoPix() { return descontoPix; }
  public void setDescontoPix(BigDecimal valor) { descontoPix = valor; }
  public boolean somentePix() { return descontoPix.signum() > 0; }
  @Column(name = "desconto_combo", nullable = false, precision = 10, scale = 2)
  private BigDecimal descontoCombo = BigDecimal.ZERO;
  public BigDecimal getDescontoCombo() { return descontoCombo; }
  public void setDescontoCombo(BigDecimal valor) { descontoCombo = valor; }

  private String enderecoEntrega;
  private String nomeDestinatario;
  private String telefoneContato;
  private String cepEntrega;
  private String cidadeEntrega;
  private String estadoEntrega;
  private String complementoEntrega;
  private String observacoes;

  @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL)
  private List<ItemPedido> itens;

  public enum Status {
    PENDENTE,
    CONFIRMADO,
    ENVIADO,
    ENTREGUE,
    CANCELADO
  }

  // Getters e Setters
  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public String getNumero() {
    return numero;
  }

  public void setNumero(String numero) {
    this.numero = numero;
  }

  public Usuario getUsuario() {
    return usuario;
  }

  public void setUsuario(Usuario usuario) {
    this.usuario = usuario;
  }

  public LocalDateTime getDataPedido() {
    return dataPedido;
  }

  public void setDataPedido(LocalDateTime dataPedido) {
    this.dataPedido = dataPedido;
  }

  public Status getStatus() {
    return status;
  }

  public void setStatus(Status status) {
    this.status = status;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public void setTotal(BigDecimal total) {
    this.total = total;
  }

  public BigDecimal getSubtotal() {
    return subtotal;
  }

  public void setSubtotal(BigDecimal subtotal) {
    this.subtotal = subtotal;
  }

  public BigDecimal getFrete() {
    return frete;
  }

  public void setFrete(BigDecimal frete) {
    this.frete = frete;
  }

  public BigDecimal getDesconto() {
    return desconto;
  }

  public void setDesconto(BigDecimal desconto) {
    this.desconto = desconto;
  }

  public String getEnderecoEntrega() {
    return enderecoEntrega;
  }

  public void setEnderecoEntrega(String enderecoEntrega) {
    this.enderecoEntrega = enderecoEntrega;
  }

  public String getNomeDestinatario() {
    return nomeDestinatario;
  }

  public void setNomeDestinatario(String nomeDestinatario) {
    this.nomeDestinatario = nomeDestinatario;
  }

  public String getTelefoneContato() {
    return telefoneContato;
  }

  public void setTelefoneContato(String telefoneContato) {
    this.telefoneContato = telefoneContato;
  }

  public String getCepEntrega() {
    return cepEntrega;
  }

  public void setCepEntrega(String cepEntrega) {
    this.cepEntrega = cepEntrega;
  }

  public String getCidadeEntrega() {
    return cidadeEntrega;
  }

  public void setCidadeEntrega(String cidadeEntrega) {
    this.cidadeEntrega = cidadeEntrega;
  }

  public String getEstadoEntrega() {
    return estadoEntrega;
  }

  public void setEstadoEntrega(String estadoEntrega) {
    this.estadoEntrega = estadoEntrega;
  }

  public String getComplementoEntrega() {
    return complementoEntrega;
  }

  public void setComplementoEntrega(String complementoEntrega) {
    this.complementoEntrega = complementoEntrega;
  }

  public String getObservacoes() {
    return observacoes;
  }

  public void setObservacoes(String observacoes) {
    this.observacoes = observacoes;
  }

  public List<ItemPedido> getItens() {
    return itens;
  }

  public void setItens(List<ItemPedido> itens) {
    this.itens = itens == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(itens);
  }
}
