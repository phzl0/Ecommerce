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
  /** Dias corridos depois do prazo de resposta da reclamação para o reembolso automático. */
  @Column(name = "reclamacao_dias_reembolso_auto", nullable = false) public int reclamacaoDiasReembolsoAuto = 1;
  /** Dias úteis para a loja confirmar um cancelamento cuja separação já começou. */
  @Column(name = "cancelamento_dias_confirmar", nullable = false) public int cancelamentoDiasConfirmar = 2;
  /** Dias após a entrega para lembrar de avaliar (só se ainda faltar avaliação). */
  @Column(name = "avaliacao_lembrete_dias", nullable = false) public int avaliacaoLembreteDias = 7;
  /** Dias após liberar o código para pedir a avaliação de pedido só digital. */
  @Column(name = "avaliacao_digital_dias", nullable = false) public int avaliacaoDigitalDias = 3;
  /** Margem bruta mínima (% sobre o preço de venda) que uma promoção precisa manter. */
  @Column(name = "margem_minima_promocao", nullable = false) public int margemMinimaPromocao = 20;
  /** Marketplace: dias depois da entrega para o dinheiro do vendedor ficar disponível (exemplo: 7). */
  @Column(name = "marketplace_dias_liberacao", nullable = false) public int marketplaceDiasLiberacao = 7;
  @Column(name = "atualizado_em") public LocalDateTime atualizadoEm;
  @Column(name = "atualizado_por", length = 254) public String atualizadoPor;

  public String getEmailAlertas() { return emailAlertas; }
  public int getReclamacaoDiasResposta() { return reclamacaoDiasResposta; }
  public int getReclamacaoDiasSemPrevisao() { return reclamacaoDiasSemPrevisao; }
  public int getPerguntasMaxPendentes() { return perguntasMaxPendentes; }
  public int getReclamacaoDiasReembolsoAuto() { return reclamacaoDiasReembolsoAuto; }
  public int getCancelamentoDiasConfirmar() { return cancelamentoDiasConfirmar; }
  public int getAvaliacaoLembreteDias() { return avaliacaoLembreteDias; }
  public int getAvaliacaoDigitalDias() { return avaliacaoDigitalDias; }
  public int getMargemMinimaPromocao() { return margemMinimaPromocao; }
  public LocalDateTime getAtualizadoEm() { return atualizadoEm; }
  public String getAtualizadoPor() { return atualizadoPor; }
}
