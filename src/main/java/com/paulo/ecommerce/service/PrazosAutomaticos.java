package com.paulo.ecommerce.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Rotinas do pós-venda que dependem de prazo (decisões de 15/12/2026): reclamação "não recebi" sem
 * resposta da loja e cancelamento não confirmado viram reembolso aprovado; e-mails extras de
 * avaliação. Cada item roda na própria transação; uma falha não impede os outros e é tentada de
 * novo na próxima rodada.
 */
@Component
public class PrazosAutomaticos {
  private static final Logger log = LoggerFactory.getLogger(PrazosAutomaticos.class);
  private final ReclamacaoService reclamacoes;
  private final CancelamentoService cancelamentos;
  private final AvaliacaoLembreteService avaliacoes;

  public PrazosAutomaticos(ReclamacaoService reclamacoes, CancelamentoService cancelamentos,
      AvaliacaoLembreteService avaliacoes) {
    this.reclamacoes = reclamacoes;
    this.cancelamentos = cancelamentos;
    this.avaliacoes = avaliacoes;
  }

  @Scheduled(fixedDelay = 15 * 60_000, initialDelay = 120_000)
  public void executar() {
    for (Long id : reclamacoes.semRespostaVencidas()) {
      try {
        if (reclamacoes.reembolsarSemResposta(id)) log.info("Reclamação {} reembolsada automaticamente", id);
      } catch (RuntimeException e) {
        log.warn("Reclamação {} sem reembolso automático: {}", id, e.getMessage());
      }
    }
    for (Long id : cancelamentos.prazoVencido()) {
      try {
        cancelamentos.aprovarVencido(id);
      } catch (RuntimeException e) {
        log.warn("Cancelamento do pedido {} sem aprovação automática: {}", id, e.getMessage());
      }
    }
  }

  @Scheduled(fixedDelay = 60 * 60_000, initialDelay = 300_000)
  public void enviarAvaliacoes() {
    var ids = new java.util.LinkedHashSet<>(avaliacoes.lembretesDevidos());
    ids.addAll(avaliacoes.digitaisDevidos());
    for (Long id : ids) {
      try {
        avaliacoes.enviar(id);
      } catch (RuntimeException e) {
        log.warn("Pedido {} sem e-mail de avaliação: {}", id, e.getMessage());
      }
    }
  }
}
