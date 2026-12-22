package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Pedido de troca de e-mail (etapa D2): só vale com o link enviado ao endereço novo. O token fica como SHA-256. */
@Entity
@Table(name = "email_trocas")
public class EmailTroca {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(name = "novo_email", nullable = false, length = 160) public String novoEmail;
  @Column(name = "token_hash", nullable = false, length = 64, unique = true) public String tokenHash;
  @Column(name = "expira_em", nullable = false) public LocalDateTime expiraEm;
  @Column(name = "usado_em") public LocalDateTime usadoEm;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm = LocalDateTime.now();
}
