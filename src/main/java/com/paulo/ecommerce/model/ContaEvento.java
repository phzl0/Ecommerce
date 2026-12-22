package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Atividade de segurança da conta (etapa D1): só rótulo do aparelho, IP cortado e resumo da sessão. */
@Entity
@Table(name = "conta_eventos")
public class ContaEvento {
  public enum Tipo { LOGIN, LOGIN_NOVO_APARELHO, SENHA_ALTERADA, SESSAO_ENCERRADA, OUTRAS_SESSOES_ENCERRADAS, CODIGO_ERRADO, EMAIL_ALTERADO }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 30) public Tipo tipo;
  @Column(length = 80) public String dispositivo;
  @Column(length = 45) public String ip;
  @Column(name = "sessao_hash", length = 64) public String sessaoHash;
  /** SHA-256 do cookie do aparelho confirmado (etapa D2); nunca o cookie. */
  @Column(name = "aparelho_hash", length = 64) public String aparelhoHash;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm = LocalDateTime.now();

  public boolean login() { return tipo == Tipo.LOGIN || tipo == Tipo.LOGIN_NOVO_APARELHO; }
}
