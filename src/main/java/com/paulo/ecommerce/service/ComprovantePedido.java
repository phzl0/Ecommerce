package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.ItemPedido;
import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.PedidoExpedicao;
import com.paulo.ecommerce.model.Produto;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Comprovante de compra para o cliente imprimir ou salvar em PDF. Não é documento fiscal. Usa só os dados guardados no pedido. */
public record ComprovantePedido(
    Long id, String numero, LocalDateTime data, String situacao, String formaPagamento, LocalDateTime pagoEm,
    String cliente, String cpf, String email,
    boolean entrega, String destinatario, String endereco, String cidade, String cep,
    List<Linha> itens, BigDecimal subtotal, BigDecimal frete, BigDecimal desconto, BigDecimal economiaPix,
    BigDecimal reembolsado, BigDecimal total, LocalDateTime emitidoEm, BigDecimal descontoCombo) {

  public record Linha(String nome, String sku, int quantidade, BigDecimal unitario, BigDecimal valor, String garantia, boolean digital) {}

  /** Só depois da compra aprovada (ou prêmio/troca, que não passam por pagamento). */
  public static boolean disponivel(Pedido p) {
    if (p.isRecompensa() || p.getPedidoOrigemId() != null) return true;
    var pg = p.getPagamento();
    return pg != null && (pg.getPagoEm() != null || pg.getStatus() == Pagamento.StatusPagamento.APROVADO
        || pg.getStatus() == Pagamento.StatusPagamento.REEMBOLSADO);
  }

  public static ComprovantePedido de(Pedido p, PedidoExpedicao envio, LocalDateTime agora) {
    var itens = p.getItens() == null ? List.<ItemPedido>of() : p.getItens();
    boolean fisico = p.getTemporadaPasseId() == null && itens.stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
    var pg = p.getPagamento();
    var usuario = p.getUsuario();
    // O endereço guardado no pedido já vem completo (complemento, cidade e CEP); cidade só aparece à parte em pedidos antigos sem ele.
    String endereco = p.getEnderecoEntrega();
    String cidade = endereco != null || p.getCidadeEntrega() == null ? null
        : p.getCidadeEntrega() + (p.getEstadoEntrega() == null ? "" : " / " + p.getEstadoEntrega());
    return new ComprovantePedido(p.getId(), p.getNumero(), p.getDataPedido(), SituacaoPedido.de(p, envio, agora).titulo(),
        forma(p), pg == null ? null : pg.getPagoEm(),
        usuario.getNome(), Cpf.mascarar(usuario.getCpf()), usuario.getEmail(),
        fisico, p.getNomeDestinatario() == null ? usuario.getNome() : p.getNomeDestinatario(), endereco, cidade, cidade == null ? null : p.getCepEntrega(),
        itens.stream().map(ComprovantePedido::linha).toList(),
        p.getSubtotal(), p.getFrete(), p.getDesconto(), p.getDescontoPix(), p.getValorReembolsado(), p.getTotal(), agora, p.getDescontoCombo());
  }

  private static Linha linha(ItemPedido i) {
    var unitario = i.getPrecoUnitario() == null ? BigDecimal.ZERO : i.getPrecoUnitario();
    boolean digital = i.getTipo() == Produto.Tipo.DIGITAL;
    String garantia = digital ? null : i.getGarantiaMeses() != null
        ? i.getGarantiaMeses() + (i.getGarantiaMeses() == 1 ? " mês" : " meses") + " de fábrica + 90 dias legal"
        : "90 dias (garantia legal)";
    return new Linha(i.getNomeSnapshot(), i.getSkuSnapshot(), i.getQuantidade(), unitario,
        unitario.multiply(BigDecimal.valueOf(i.getQuantidade())), garantia, digital);
  }

  private static String forma(Pedido p) {
    if (p.isRecompensa()) return "Recompensa da conta (sem pagamento)";
    if (p.getPedidoOrigemId() != null) return "Troca (sem pagamento)";
    var metodo = p.getPagamento() == null ? null : p.getPagamento().getMetodo();
    if (metodo == null) return p.somentePix() ? "Pix" : "Mercado Pago";
    return switch (metodo) {
      case PIX -> "Pix";
      case CARTAO_CREDITO -> "Cartão de crédito";
      case CARTAO_DEBITO -> "Cartão de débito";
      case BOLETO -> "Boleto";
    };
  }
}
