package com.paulo.ecommerce.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** Configurações da operação editáveis no admin (linha única, id = 1). */
@Entity
@Table(name = "loja_config")
public class LojaConfig {
  @Id public Short id = 1;
  @Column(name = "email_alertas", length = 254) public String emailAlertas;
  @Column(name = "reclamacao_dias_resposta", nullable = false) public int reclamacaoDiasResposta = 2;
  @Column(name = "reclamacao_dias_sem_previsao", nullable = false) public int reclamacaoDiasSemPrevisao = 15;
  @Column(name = "perguntas_max_pendentes", nullable = false) public int perguntasMaxPendentes = 5;
  @Column(name = "atualizado_em") public LocalDateTime atualizadoEm;
  @Column(name = "atualizado_por", length = 254) public String atualizadoPor;

  public String getEmailAlertas() { return emailAlertas; }
  public int getReclamacaoDiasResposta() { return reclamacaoDiasResposta; }
  public int getReclamacaoDiasSemPrevisao() { return reclamacaoDiasSemPrevisao; }
  public int getPerguntasMaxPendentes() { return perguntasMaxPendentes; }
  public LocalDateTime getAtualizadoEm() { return atualizadoEm; }
  public String getAtualizadoPor() { return atualizadoPor; }
}
