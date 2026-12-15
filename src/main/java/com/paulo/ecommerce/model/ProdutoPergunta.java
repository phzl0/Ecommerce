package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "produto_perguntas", uniqueConstraints = @UniqueConstraint(columnNames = {"usuario_id", "chave"}))
public class ProdutoPergunta {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "produto_id", nullable = false) public Long produtoId;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(nullable = false, length = 500) public String pergunta;
  @Column(length = 1000) public String resposta;
  /** PENDENTE, RESPONDIDA ou OCULTA (spam/ofensiva: some da loja). */
  @Column(nullable = false, length = 20) public String estado = "PENDENTE";
  @Column(nullable = false, length = 80) public String chave;
  @Column(name = "criada_em", nullable = false) public LocalDateTime criadaEm = LocalDateTime.now();
  @Column(name = "respondida_em") public LocalDateTime respondidaEm;
  @Column(name = "respondida_por", length = 254) public String respondidaPor;

  public Long getId() { return id; }
  public Long getProdutoId() { return produtoId; }
  public String getPergunta() { return pergunta; }
  public String getResposta() { return resposta; }
  public String getEstado() { return estado; }
  public LocalDateTime getCriadaEm() { return criadaEm; }
  public LocalDateTime getRespondidaEm() { return respondidaEm; }
  public String getRespondidaPor() { return respondidaPor; }
}
