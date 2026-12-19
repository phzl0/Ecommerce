package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "pedido_reclamacoes", uniqueConstraints = @UniqueConstraint(columnNames = {"pedido_id", "chave"}))
public class PedidoReclamacao {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "pedido_id", nullable = false) public Long pedidoId;
  /** ABERTA ou RESOLVIDA. */
  @Column(nullable = false, length = 20) public String estado = "ABERTA";
  @Column(nullable = false, length = 1000) public String relato;
  @Column(nullable = false, length = 80) public String chave;
  @Column(name = "aberta_em", nullable = false) public LocalDateTime abertaEm = LocalDateTime.now();
  @Column(name = "responder_ate", nullable = false) public LocalDateTime responderAte;
  /** REENVIO, REEMBOLSO, ENTREGUE (comprovada pela loja) ou RECEBIDO (cliente confirmou). */
  @Column(length = 20) public String resolucao;
  @Column(length = 1000) public String resposta;
  @Column(name = "resolvida_em") public LocalDateTime resolvidaEm;
  @Column(name = "resolvida_por", length = 254) public String resolvidaPor;

  public Long getId() { return id; }
  public Long getPedidoId() { return pedidoId; }
  public String getEstado() { return estado; }
  public String getRelato() { return relato; }
  public LocalDateTime getAbertaEm() { return abertaEm; }
  public LocalDateTime getResponderAte() { return responderAte; }
  public String getResolucao() { return resolucao; }
  public String getResposta() { return resposta; }
  public LocalDateTime getResolvidaEm() { return resolvidaEm; }
  public String getResolvidaPor() { return resolvidaPor; }
  public boolean isAtrasada() { return "ABERTA".equals(estado) && LocalDateTime.now().isAfter(responderAte); }
}
