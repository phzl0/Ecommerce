package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Mensagem da loja entregue no Correio de todos os clientes. */
@Entity
@Table(name = "anuncios")
public class Anuncio {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @Column(nullable = false, length = 140) public String titulo;
  @Column(nullable = false, length = 2000) public String mensagem;
  @Column(length = 120) public String destino;
  @Column(nullable = false) public int destinatarios;
  @Column(nullable = false) public LocalDateTime criadoEm;
  @Column(nullable = false) public String criadoPor;
  public LocalDateTime retiradoEm;
}
