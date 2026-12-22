package com.paulo.ecommerce.model;

import jakarta.persistence.*;

/** Endereço salvo na conta. Cada cliente pode ter vários e exatamente um principal. */
@Entity
@Table(name = "enderecos_entrega", indexes = @Index(name = "idx_enderecos_usuario", columnList = "usuario_id"))
public class EnderecoEntrega {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(length = 40) public String apelido;
  @Column(nullable = false) public boolean principal;
  @Column(nullable = false, length = 9) public String cep;
  @Column(nullable = false, length = 120) public String endereco;
  @Column(nullable = false, length = 20) public String numero;
  @Column(length = 80) public String complemento;
  @Column(nullable = false, length = 80) public String bairro;
  @Column(nullable = false, length = 80) public String cidade;
  @Column(nullable = false, length = 2) public String estado;
}
