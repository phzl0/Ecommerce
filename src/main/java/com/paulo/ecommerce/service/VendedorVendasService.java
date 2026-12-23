package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vendas do vendedor terceiro (marketplace, etapa 3). Ele vê só os próprios itens de pedidos pagos. O endereço do
 * cliente aparece só quando é ele quem envia (precisa dele para postar). Informar o rastreio fecha o pacote dele;
 * quando todos os pacotes saíram, o pedido vira Enviado.
 */
@Service
public class VendedorVendasService {
  private final ItemPedidoRepository itens;
  private final PedidoPacoteRepository pacotes;
  private final PedidoExpedicaoRepository expedicoes;
  private final PedidoService pedidos;
  private final PedidoMovimentacaoRepository historico;
  private final NotificacaoService notificacoes;

  public VendedorVendasService(ItemPedidoRepository itens, PedidoPacoteRepository pacotes,
      PedidoExpedicaoRepository expedicoes, PedidoService pedidos, PedidoMovimentacaoRepository historico,
      NotificacaoService notificacoes) {
    this.itens = itens;
    this.pacotes = pacotes;
    this.expedicoes = expedicoes;
    this.pedidos = pedidos;
    this.historico = historico;
    this.notificacoes = notificacoes;
  }

  public record Linha(String nome, String sku, int quantidade, BigDecimal precoUnitario, BigDecimal total,
      String envio, BigDecimal comissaoPercentual) {}

  public record Venda(Long pedidoId, String numero, LocalDateTime data, String status, String cliente,
      List<Linha> linhas, BigDecimal total, boolean voceEnvia, String etapaPacote, String transportadora,
      String codigo, String url, String endereco) {}

  @Transactional(readOnly = true)
  public List<Venda> vendas(Vendedor v) {
    var porPedido = new LinkedHashMap<Long, List<ItemPedido>>();
    for (var i : itens.vendidosPor(v.getId())) porPedido.computeIfAbsent(i.getPedido().getId(), k -> new ArrayList<>()).add(i);
    var lista = new ArrayList<Venda>();
    for (var grupo : porPedido.values()) {
      Pedido p = grupo.get(0).getPedido();
      var linhas = grupo.stream().map(i -> new Linha(i.getNomeSnapshot(), i.getSkuSnapshot(), i.getQuantidade(),
          i.getPrecoUnitario(), i.getPrecoUnitario().multiply(BigDecimal.valueOf(i.getQuantidade())),
          i.getEnvioPor() == Produto.Envio.VENDEDOR ? "Por você" : "Pela LEVEL (Full)", i.getComissaoPercentual())).toList();
      var pacote = pacotes.findByPedidoIdAndVendedorId(p.getId(), v.getId()).orElse(null);
      boolean voceEnvia = pacote != null;
      String endereco = voceEnvia && pacote.etapa != PedidoPacote.Etapa.ENTREGUE
          ? String.join(", ", Objects.toString(p.getNomeDestinatario(), ""), Objects.toString(p.getEnderecoEntrega(), ""),
              Objects.toString(p.getComplementoEntrega(), ""), Objects.toString(p.getCidadeEntrega(), "") + "/" + Objects.toString(p.getEstadoEntrega(), ""),
              "CEP " + Objects.toString(p.getCepEntrega(), "")).replaceAll(", ,", ",")
          : null;
      lista.add(new Venda(p.getId(), p.getNumero(), p.getDataPedido(), p.getStatus().name(),
          primeiroNome(p.getUsuario().getNome()), linhas, linhas.stream().map(Linha::total).reduce(BigDecimal.ZERO, BigDecimal::add),
          voceEnvia, pacote == null ? null : pacote.etapa.name(), pacote == null ? null : pacote.transportadora,
          pacote == null ? null : pacote.codigo, pacote == null ? null : pacote.url, endereco));
    }
    return lista;
  }

  @Transactional(readOnly = true)
  public long aEnviar(Vendedor v) {
    return pacotes.countByVendedorIdAndEtapa(v.getId(), PedidoPacote.Etapa.A_ENVIAR);
  }

  /** O vendedor informa o rastreio do pacote dele. Só depois do pagamento aprovado e antes da entrega. */
  @Transactional
  public void enviar(Vendedor v, Long pedidoId, String transportadora, String codigo, String url) {
    var p = pedidos.bloquearPedido(pedidoId);
    var pacote = pacotes.findByPedidoIdAndVendedorId(pedidoId, v.getId())
        .orElseThrow(() -> new IllegalArgumentException("Pacote não encontrado."));
    boolean pago = p.getPagamento() != null && p.getPagamento().getStatus() == Pagamento.StatusPagamento.APROVADO;
    if (!pago || p.getStatus() != Pedido.Status.CONFIRMADO)
      throw new IllegalStateException(p.getStatus() == Pedido.Status.CANCELADO ? "Pedido cancelado: não envie." : "Este pedido não está pronto para envio.");
    transportadora = texto(transportadora, 100);
    codigo = texto(codigo, 80);
    url = ExpedicaoService.urlSegura(url);
    if (pacote.etapa == PedidoPacote.Etapa.ENVIADO) {
      if (Objects.equals(pacote.codigo, codigo) && Objects.equals(pacote.transportadora, transportadora)) return;
    }
    pacote.transportadora = transportadora;
    pacote.codigo = codigo;
    pacote.url = url;
    boolean primeiraVez = pacote.etapa == PedidoPacote.Etapa.A_ENVIAR;
    pacote.etapa = PedidoPacote.Etapa.ENVIADO;
    if (pacote.enviadoEm == null) pacote.enviadoEm = LocalDateTime.now();
    pacotes.saveAndFlush(pacote);
    historico.save(new PedidoMovimentacao(pedidoId, p.getStatus(),
        (primeiraVez ? "Pacote enviado por " : "Rastreio atualizado por ") + v.getNomeLoja()));
    boolean faltaVendedor = pacotes.findByPedidoIdOrderByIdAsc(pedidoId).stream().anyMatch(x -> x.etapa == PedidoPacote.Etapa.A_ENVIAR);
    boolean faltaLevel = p.getItens().stream().anyMatch(ItemPedido::enviadoPelaLevel)
        && expedicoes.findById(pedidoId).map(e -> e.enviadoEm == null).orElse(true);
    if (!faltaVendedor && !faltaLevel) {
      pedidos.atualizarStatusOperacional(pedidoId, Pedido.Status.ENVIADO);
    } else if (primeiraVez) {
      notificacoes.registrar(p.getUsuario().getId(), "Um pacote foi enviado",
          "Pedido " + p.getNumero() + ": o pacote de " + v.getNomeLoja() + " está a caminho.", "/pedidos/" + pedidoId);
    }
  }

  private static String primeiroNome(String nome) {
    if (nome == null || nome.isBlank()) return "Cliente";
    return nome.strip().split("\\s+")[0];
  }

  private static String texto(String valor, int limite) {
    if (valor == null || valor.strip().isEmpty() || valor.length() > limite || valor.chars().anyMatch(Character::isISOControl))
      throw new IllegalArgumentException("Informe transportadora e código de rastreio válidos.");
    return valor.strip();
  }
}
