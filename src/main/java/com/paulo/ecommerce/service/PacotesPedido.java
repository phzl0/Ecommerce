package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.repository.PedidoPacoteRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Pacotes do pedido no marketplace (etapa 3), tirados do {@link PedidoService} sem mudar o comportamento:
 * um pacote por vendedor que envia o próprio produto; o da LEVEL (inclusive Full) segue na expedição.
 */
@Component
class PacotesPedido {
  private final PedidoPacoteRepository pacotes;
  private final PedidoExpedicaoRepository expedicoes;
  private final FreteService frete;
  private final VendedorFinanceiroService financeiro;

  PacotesPedido(PedidoPacoteRepository pacotes, PedidoExpedicaoRepository expedicoes, FreteService frete,
      VendedorFinanceiroService financeiro) {
    this.pacotes = pacotes;
    this.expedicoes = expedicoes;
    this.frete = frete;
    this.financeiro = financeiro;
  }

  private static boolean doVendedor(ItemPedido i) {
    return i.getVendedor() != null && i.getTipo() == Produto.Tipo.FISICO && i.getEnvioPor() == Produto.Envio.VENDEDOR;
  }

  /** Na criação do pedido: um pacote por vendedor que envia, com o frete cotado só para os itens dele. */
  void criar(Pedido pedido, List<ItemPedido> itens) {
    itens.stream().filter(PacotesPedido::doVendedor).map(ItemPedido::getVendedor).distinct().forEach(v -> {
      var pacote = new PedidoPacote();
      pacote.pedidoId = pedido.getId();
      pacote.vendedor = v;
      var doPacote = itens.stream().filter(i -> i.getVendedor() == v && doVendedor(i))
          .map(i -> new FreteService.Item(i.getProduto(), i.getQuantidade())).toList();
      BigDecimal cheio = doPacote.stream().map(i -> i.produto().getPreco().multiply(BigDecimal.valueOf(i.quantidade())))
          .reduce(BigDecimal.ZERO, BigDecimal::add);
      var cotacao = frete.cotar(pedido.getEstadoEntrega(), doPacote, cheio);
      pacote.frete = cotacao.valor() == null ? BigDecimal.ZERO : cotacao.valor();
      pacotes.save(pacote);
    });
  }

  /**
   * Ao marcar Enviado: o pacote da LEVEL só existe com item físico dela (conferido e com rastreio); os dos
   * vendedores precisam ter saído todos. Pedido só de vendedores ganha aqui o registro de envio, com o rastreio
   * do primeiro pacote, para a linha do tempo, os prazos de devolução e a entrega funcionarem como antes.
   */
  void conferirEnvio(Pedido pedido) {
    if (pedido.getItens().stream().anyMatch(ItemPedido::enviadoPelaLevel)) {
      var envio = expedicoes.findById(pedido.getId())
          .orElseThrow(() -> new IllegalStateException("Separe e confira os itens antes de enviar."));
      if (!("CONFERIDO".equals(envio.etapa) || "ENVIADO".equals(envio.etapa)) || envio.transportadora == null || envio.codigo == null)
        throw new IllegalStateException("Conferência e rastreamento são obrigatórios para o envio.");
      if (envio.enviadoEm == null) { envio.etapa = "ENVIADO"; envio.enviadoEm = LocalDateTime.now(); }
    } else if (expedicoes.findById(pedido.getId()).isEmpty()) {
      var primeiro = pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).stream().findFirst().orElse(null);
      var envio = new PedidoExpedicao();
      envio.pedidoId = pedido.getId();
      envio.etapa = "ENVIADO";
      envio.enviadoEm = LocalDateTime.now();
      if (primeiro != null) { envio.transportadora = primeiro.transportadora; envio.codigo = primeiro.codigo; envio.url = primeiro.url; }
      expedicoes.save(envio);
    }
    if (pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).stream().anyMatch(x -> x.etapa == PedidoPacote.Etapa.A_ENVIAR))
      throw new IllegalStateException("Ainda há pacote de vendedor por enviar.");
  }

  /** Ao marcar Entregue: envio e pacotes entregues e as vendas dos vendedores entram no financeiro. */
  void entregar(Pedido pedido) {
    var agora = LocalDateTime.now();
    expedicoes.findById(pedido.getId()).ifPresent(e -> { e.etapa = "ENTREGUE"; e.entregueEm = agora; });
    pacotes.findByPedidoIdOrderByIdAsc(pedido.getId()).forEach(x -> { x.etapa = PedidoPacote.Etapa.ENTREGUE; x.entregueEm = agora; });
    financeiro.registrarVendas(pedido, agora.toLocalDate());
  }
}
