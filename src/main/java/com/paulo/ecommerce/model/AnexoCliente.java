package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Foto enviada pelo cliente. {@code contexto} nulo = ainda não foi usada em nenhuma mensagem. */
@Entity
@Table(name = "anexos_cliente")
public class AnexoCliente {
  public enum Contexto { ATENDIMENTO, DEVOLUCAO, AVALIACAO }

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
  @Column(name = "usuario_id", nullable = false) public Long usuarioId;
  @Column(nullable = false, unique = true, length = 60) public String arquivo;
  @Enumerated(EnumType.STRING) @Column(length = 20) public Contexto contexto;
  @Column(name = "referencia_id") public Long referenciaId;
  @Column(name = "criado_em", nullable = false) public LocalDateTime criadoEm;
}
