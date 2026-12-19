package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Um passo do tutorial do passe; título e texto editáveis no admin (etapa 7). */
@Entity
@Table(name = "tutorial_passos")
public class TutorialPasso {
  @Id @Column(length = 20) public String chave;
  @Column(nullable = false) public int ordem;
  @Column(nullable = false, length = 80) public String titulo;
  @Column(nullable = false, length = 300) public String texto;
  @Column(nullable = false, length = 20) public String alvo = "";
  @Column(name = "atualizado_em") public LocalDateTime atualizadoEm;
  @Column(name = "atualizado_por", length = 160) public String atualizadoPor;
}
