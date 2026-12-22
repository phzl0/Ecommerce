package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "confirmacao_email")
public class ConfirmacaoEmail {
  @Id public Long usuarioId;
  @Column(nullable = false, unique = true, length = 64) public String hash;
  @Column(nullable = false) public LocalDateTime enviadoEm;
  @Column(nullable = false) public LocalDateTime expiraEm;
}
