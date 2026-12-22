package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Etapas do pedido para o cliente, montadas a partir do que já aconteceu no servidor. */
final class LinhaDoTempoPedido {
  /** {@code estado}: FEITO, ATUAL (próxima a acontecer), PENDENTE ou CANCELADO. {@code em} pode ser null. */
  public record Etapa(String titulo, LocalDateTime em, String estado) {}

  private LinhaDoTempoPedido() {}

  static List<Etapa> montar(Pedido p, PedidoExpedicao envio, boolean fisico, LocalDateTime codigoLiberadoEm) {
    var marcos = new ArrayList<Etapa>();
    boolean semCobranca = p.isRecompensa() || p.getPedidoOrigemId() != null;
    var pagamento = p.getPagamento();
    LocalDateTime pagoEm = pagamento == null ? null : pagamento.getPagoEm();
    boolean avancou = p.getStatus() == Pedido.Status.CONFIRMADO || p.getStatus() == Pedido.Status.ENVIADO
        || p.getStatus() == Pedido.Status.ENTREGUE;

    marcos.add(marco("Pedido feito", true, p.getDataPedido()));
    if (!semCobranca) marcos.add(marco("Pagamento aprovado", avancou || pagoEm != null, pagoEm));
    if (fisico) {
      boolean enviado = p.getStatus() == Pedido.Status.ENVIADO || p.getStatus() == Pedido.Status.ENTREGUE
          || (envio != null && envio.enviadoEm != null);
      marcos.add(marco("Em separação", enviado || envio != null, envio == null ? null : envio.iniciadoEm));
      marcos.add(marco("Enviado", enviado, envio == null ? null : envio.enviadoEm));
      marcos.add(marco("Entregue", p.getStatus() == Pedido.Status.ENTREGUE || (envio != null && envio.entregueEm != null),
          envio == null ? null : envio.entregueEm));
    } else if (p.getTemporadaPasseId() == null) {
      marcos.add(marco("Código liberado", codigoLiberadoEm != null, codigoLiberadoEm));
    }

    if (p.getStatus() == Pedido.Status.CANCELADO) {
      var feitos = new ArrayList<>(marcos.stream().filter(m -> m.estado().equals("FEITO")).toList());
      feitos.add(new Etapa("Cancelado", null, "CANCELADO"));
      return feitos;
    }
    for (int i = 0; i < marcos.size(); i++)
      if (marcos.get(i).estado().equals("PENDENTE")) {
        marcos.set(i, new Etapa(marcos.get(i).titulo(), null, "ATUAL"));
        break;
      }
    return marcos;
  }

  private static Etapa marco(String titulo, boolean feito, LocalDateTime em) {
    return new Etapa(titulo, feito ? em : null, feito ? "FEITO" : "PENDENTE");
  }
}
