package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notificacoes")
public class Notificacao {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  public Long id;

  @Column(nullable = false) public Long usuarioId;
  @Column(nullable = false, length = 140) public String titulo;
  @Column(nullable = false, length = 300) public String mensagem;
  @Column(nullable = false, length = 120) public String destino;
  @Column(nullable = false) public LocalDateTime criadoEm;
  @Column(nullable = false) public boolean lida;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) public Tipo tipo;
  /** Texto completo, quando a mensagem é só um resumo. */
  @Column(length = 2000) public String detalhe;
  public Long anuncioId;
  /** Tirada do sino pelo cliente; continua no Correio. */
  @Column(nullable = false) public boolean ocultaSino;

  public enum Tipo {
    PEDIDO, PASSE, ANUNCIO, CONTA;

    /** A página de destino já diz de que assunto é o aviso. */
    public static Tipo doDestino(String destino) {
      if (destino.startsWith("/pedidos") || destino.startsWith("/conta/digitais")) return PEDIDO;
      if (destino.startsWith("/passe") || destino.startsWith("/eventos") || destino.startsWith("/conta/beneficios")
          || destino.startsWith("/conta/vip")) return PASSE;
      return CONTA;
    }
  }
}
