package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** A frase principal do pedido para o cliente: o que está acontecendo e quando chega. */
public record SituacaoPedido(String titulo, String detalhe) {
  private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm");

  public static SituacaoPedido de(Pedido p, PedidoExpedicao envio, LocalDateTime agora) {
    var hoje = agora.toLocalDate();
    boolean fisico = p.getTemporadaPasseId() == null && p.getItens() != null
        && p.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
    return switch (p.getStatus()) {
      case PENDENTE -> pendente(p, agora);
      case CONFIRMADO -> {
        if (p.getCancelamentoSolicitadoEm() != null)
          yield new SituacaoPedido("Cancelamento em andamento", "O pedido não será enviado.");
        if (p.getTemporadaPasseId() != null) yield new SituacaoPedido("Compra aprovada", "Seu passe já está na conta.");
        if (!fisico) yield new SituacaoPedido("Seus produtos já estão liberados", "Acesse em Minha conta, Produtos digitais.");
        yield aCaminho(p, hoje, "Estamos preparando o pacote.", "Estamos preparando o pacote");
      }
      case ENVIADO -> aCaminho(p, hoje, "O pacote já saiu da loja.", "O pacote está a caminho");
      case ENTREGUE -> new SituacaoPedido(envio == null || envio.entregueEm == null ? "Entregue"
          : "Entregue em " + EstimativaEntrega.diaMes(envio.entregueEm.toLocalDate()), null);
      case CANCELADO -> new SituacaoPedido("Pedido cancelado", p.getValorReembolsado().signum() > 0
          ? "Reembolso de " + moeda(p.getValorReembolsado()) + " confirmado." : null);
    };
  }

  private static SituacaoPedido pendente(Pedido p, LocalDateTime agora) {
    var limite = p.getDataPedido().plusHours(24);
    if (limite.isBefore(agora)) return new SituacaoPedido("Reserva expirada", "O pedido será cancelado. Você pode comprar de novo.");
    String prazo = "Pague até " + limite.format(DATA_HORA) + " para manter a reserva.";
    boolean recusado = p.getPagamento() != null && p.getPagamento().getStatus() == Pagamento.StatusPagamento.RECUSADO;
    return new SituacaoPedido(recusado ? "Pagamento recusado" : "Aguardando pagamento",
        recusado ? "Tente de novo ou troque a forma de pagamento. " + prazo : prazo);
  }

  /** Sem previsão (prêmio, troca, pedido antigo) ou com o prazo vencido, a frase não promete data. */
  private static SituacaoPedido aCaminho(Pedido p, LocalDate hoje, String detalhe, String semPrevisao) {
    var inicio = FreteService.inicioContagem(p);
    var chegada = EstimativaEntrega.texto(inicio, p.getPrazoEntregaMin(), p.getPrazoEntregaMax(), hoje);
    if (chegada != null) return new SituacaoPedido(chegada, detalhe);
    if (inicio == null || p.getPrazoEntregaMax() == null) return new SituacaoPedido(semPrevisao, null);
    return new SituacaoPedido("Sua entrega está atrasada", "A previsão era até "
        + EstimativaEntrega.diaMes(FreteService.somarDiasUteis(inicio, p.getPrazoEntregaMax())) + ".");
  }

  static String moeda(BigDecimal valor) {
    return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(valor);
  }
}
