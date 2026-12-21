package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.repository.PedidoDevolucaoRepository;
import com.paulo.ecommerce.repository.PedidoReclamacaoRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Reclamações" da conta (etapa D5): junta, de todos os pedidos do cliente, as reclamações de pedido não recebido e as
 * trocas e devoluções, com a situação e a resposta da loja. Só leitura: abrir e acompanhar continua na página do pedido.
 */
@Service
public class MinhasReclamacoesService {
  /** Um caso: {@code tipo} é NAO_RECEBIDO, TROCA ou DEVOLUCAO; {@code estado} é o código do registro de origem. */
  public record Caso(String tipo, Long id, Long pedidoId, String numero, String produto, String imagem, String estado,
      boolean aberto, LocalDateTime abertaEm, LocalDateTime responderAte, String resolucao, String resposta) {}
  /** Pedido pago, para "Tive um problema com uma compra". */
  public record PedidoRecente(Long id, String numero, String produto, String imagem, LocalDateTime data, int itens) {}
  public record Painel(List<Caso> casos, List<PedidoRecente> pedidos) {}

  private static final Set<String> DEVOLUCAO_ABERTA = Set.of("SOLICITADA", "AUTORIZADA", "RECEBIDA");

  private final UsuarioRepository usuarios;
  private final PedidoRepository pedidos;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoDevolucaoRepository devolucoes;

  public MinhasReclamacoesService(UsuarioRepository usuarios, PedidoRepository pedidos, PedidoReclamacaoRepository reclamacoes,
      PedidoDevolucaoRepository devolucoes) {
    this.usuarios = usuarios;
    this.pedidos = pedidos;
    this.reclamacoes = reclamacoes;
    this.devolucoes = devolucoes;
  }

  @Transactional(readOnly = true)
  public Painel painel(String conta) {
    Long usuario = usuarios.findByEmail(conta).orElseThrow().getId();
    Map<Long, Pedido> meus = new LinkedHashMap<>();
    pedidos.findByUsuarioIdOrderByDataPedidoDesc(usuario).forEach(p -> meus.put(p.getId(), p));
    List<Caso> casos = new ArrayList<>();
    if (!meus.isEmpty()) {
      var rotulos = ReclamacaoService.rotulos();
      for (var r : reclamacoes.findByPedidoIdInOrderByIdDesc(meus.keySet())) {
        var p = meus.get(r.pedidoId);
        var item = p.getItens().isEmpty() ? null : p.getItens().get(0);
        casos.add(new Caso("NAO_RECEBIDO", r.id, p.getId(), p.getNumero(), item == null ? "Pedido" : item.getNomeSnapshot(),
            item == null ? null : item.getImagemSnapshot(), r.estado, "ABERTA".equals(r.estado), r.abertaEm,
            "ABERTA".equals(r.estado) ? r.responderAte : null, r.resolucao == null ? null : rotulos.getOrDefault(r.resolucao, r.resolucao),
            r.resposta));
      }
      for (var d : devolucoes.findByPedidoIdInOrderByIdDesc(meus.keySet())) {
        var p = meus.get(d.pedidoId);
        var item = p.getItens().stream().filter(i -> i.getId().equals(d.itemId)).findFirst().orElse(null);
        casos.add(new Caso(d.tipo, d.id, p.getId(), p.getNumero(), item == null ? "Produto do pedido" : item.getNomeSnapshot(),
            item == null ? null : item.getImagemSnapshot(), d.estado, DEVOLUCAO_ABERTA.contains(d.estado), d.criadoEm, null, null,
            d.resposta));
      }
    }
    // Abertos primeiro; dentro de cada grupo, o mais novo antes.
    casos.sort(Comparator.comparing(Caso::aberto).reversed().thenComparing(Caso::abertaEm, Comparator.reverseOrder()));
    var recentes = meus.values().stream()
        .filter(p -> p.getPagamento() != null && p.getPagamento().getStatus() == Pagamento.StatusPagamento.APROVADO && !p.getItens().isEmpty())
        .limit(10)
        .map(p -> new PedidoRecente(p.getId(), p.getNumero(), p.getItens().get(0).getNomeSnapshot(), p.getItens().get(0).getImagemSnapshot(),
            p.getDataPedido(), p.getItens().size()))
        .toList();
    return new Painel(casos, recentes);
  }
}
