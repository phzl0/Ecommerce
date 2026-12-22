package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** E-mail não essencial desligado pelo cliente (etapa D3). Existir a linha = não enviar. */
@Entity
@Table(name = "email_preferencias")
public class EmailPreferencia {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(nullable = false, length = 40) public String tipo;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm = LocalDateTime.now();
}
