package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Ajuste de um e-mail automático: ligado/desligado, assunto e texto principal (nulo = padrão). */
@Entity
@Table(name = "email_config")
public class EmailConfig {
  @Id @Column(length = 60) public String tipo;
  @Column(nullable = false) public boolean ativo = true;
  @Column(length = 150) public String assunto;
  @Column(length = 1000) public String intro;
  @Column(name = "atualizado_em") public LocalDateTime atualizadoEm;
  @Column(name = "atualizado_por", length = 254) public String atualizadoPor;
}
