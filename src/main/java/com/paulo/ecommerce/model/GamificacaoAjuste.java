package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Ajuste manual de XP ou pontos VIP feito pela loja, com motivo e autor (etapa 7). */
@Entity
@Table(name = "gamificacao_ajustes")
public class GamificacaoAjuste {
  public enum Tipo { XP, VIP }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 3) public Tipo tipo;
  /** Pode ser negativa (correção para baixo). */
  @Column(nullable = false) public int quantidade;
  @Column(nullable = false, length = 300) public String motivo;
  @Column(name = "temporada_id") public Long temporadaId;
  @Column(name = "admin_email", nullable = false, length = 160) public String adminEmail;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm = LocalDateTime.now();
}
