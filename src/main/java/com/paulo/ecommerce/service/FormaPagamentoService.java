package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.repository.CupomCampanhaRepository;
import com.paulo.ecommerce.repository.CupomCampanhaUsoRepository;
import com.paulo.ecommerce.repository.PasseRecompensaResgateRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pix ou cartão num pedido ainda não pago. Os valores saem dos preços guardados na compra (normal e Pix de
 * cada item); o frete não muda, porque já é calculado sobre o preço normal. O cupom é recalculado e, se o
 * novo subtotal não atinge o mínimo dele, aquela forma fica indisponível em vez de o desconto sumir.
 */
@Service
public class FormaPagamentoService {
  /** {@code indisponivel}: motivo para não poder escolher esta forma, ou null. */
  public record Opcao(String forma, BigDecimal total, BigDecimal economia, String indisponivel) {}

  private record Valores(BigDecimal subtotal, BigDecimal descontoPix, BigDecimal desconto, BigDecimal total) {}

  private final CupomCampanhaRepository cupons;
  private final CupomCampanhaUsoRepository usos;
  private final PasseRecompensaResgateRepository resgates;

  public FormaPagamentoService(
      CupomCampanhaRepository cupons, CupomCampanhaUsoRepository usos, PasseRecompensaResgateRepository resgates) {
    this.cupons = cupons;
    this.usos = usos;
    this.resgates = resgates;
  }

  @Transactional(readOnly = true)
  public List<Opcao> opcoes(Pedido p) {
    if (p.getStatus() != Pedido.Status.PENDENTE || p.getItens() == null) return List.of();
    var opcoes = new ArrayList<Opcao>();
    for (boolean pix : new boolean[] {true, false}) {
      String forma = pix ? "pix" : "cartao";
      try {
        var v = valores(p, pix);
        opcoes.add(new Opcao(forma, v.total(), v.descontoPix(), null));
      } catch (IllegalStateException motivo) {
        opcoes.add(new Opcao(forma, null, BigDecimal.ZERO, motivo.getMessage()));
      }
    }
    return opcoes;
  }

  /** O pedido já precisa estar travado. @return true se os valores mudaram */
  @Transactional
  public boolean aplicar(Pedido p, boolean pix) {
    if (!muda(p, pix)) return false;
    var v = valores(p, pix);
    for (var item : p.getItens()) item.setPrecoUnitario(preco(item, pix));
    p.setSubtotal(v.subtotal());
    p.setDescontoPix(v.descontoPix());
    p.setDesconto(v.desconto());
    p.setTotal(v.total());
    usos.findByPedidoId(p.getId()).ifPresent(uso -> uso.desconto = v.desconto());
    return true;
  }

  private static boolean muda(Pedido p, boolean pix) {
    if (p.somentePix()) return !pix;
    return pix && p.getItens().stream().anyMatch(i -> preco(i, true).compareTo(i.getPrecoUnitario()) != 0);
  }

  private Valores valores(Pedido p, boolean pix) {
    if (!muda(p, pix)) return new Valores(p.getSubtotal(), p.getDescontoPix(), p.getDesconto(), p.getTotal());
    if (p.getItens().stream().anyMatch(i -> i.getPrecoNormal() == null))
      throw new IllegalStateException("Este pedido só pode ser pago com Pix. Para usar o cartão, faça um novo pedido.");
    BigDecimal cheio = BigDecimal.ZERO, subtotal = BigDecimal.ZERO;
    for (var item : p.getItens()) {
      var quantidade = BigDecimal.valueOf(item.getQuantidade());
      cheio = cheio.add(preco(item, false).multiply(quantidade));
      subtotal = subtotal.add(preco(item, pix).multiply(quantidade));
    }
    var desconto = desconto(p, subtotal);
    return new Valores(subtotal, cheio.subtract(subtotal), desconto, subtotal.add(p.getFrete()).subtract(desconto));
  }

  private static BigDecimal preco(ItemPedido item, boolean pix) {
    var preco = pix ? item.getPrecoPix() : item.getPrecoNormal();
    return preco == null ? item.getPrecoUnitario() : preco;
  }

  private BigDecimal desconto(Pedido p, BigDecimal subtotal) {
    if (p.getDesconto().signum() == 0) return BigDecimal.ZERO;
    var uso = usos.findByPedidoId(p.getId());
    if (uso.isPresent()) {
      var cupom = cupons.findById(uso.get().cupomId).orElseThrow();
      exigirMinimo(subtotal, cupom.pedidoMinimo);
      return CupomCampanhaService.desconto(cupom, subtotal);
    }
    resgates.findByPedidoUtilizadoId(p.getId()).ifPresent(r -> exigirMinimo(subtotal, r.getMinimoCupom()));
    return p.getDesconto();
  }

  private static void exigirMinimo(BigDecimal subtotal, BigDecimal minimo) {
    if (minimo != null && subtotal.compareTo(minimo) < 0)
      throw new IllegalStateException("Nesta forma de pagamento os produtos ficam abaixo do mínimo do seu cupom ("
          + SituacaoPedido.moeda(minimo) + ").");
  }
}
