package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pós-venda do vendedor (marketplace, etapa 5). Decidido em 22/12/2026: o vendedor responde as reclamações e as
 * trocas/devoluções dos itens dele, nos prazos de sempre; a LEVEL media pelo admin (os fluxos de antes) e pode
 * reembolsar, o que desconta do repasse dele (VendedorFinanceiroService.estornarReembolso).
 */
@Service
public class VendedorPosVendaService {
  private final ItemPedidoRepository itens;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoDevolucaoRepository devolucoes;
  private final PedidoAtendimentoRepository mensagens;
  private final PedidoRepository pedidos;
  private final NotificacaoService notificacoes;

  public VendedorPosVendaService(ItemPedidoRepository itens, PedidoReclamacaoRepository reclamacoes,
      PedidoDevolucaoRepository devolucoes, PedidoAtendimentoRepository mensagens, PedidoRepository pedidos,
      NotificacaoService notificacoes) {
    this.itens = itens;
    this.reclamacoes = reclamacoes;
    this.devolucoes = devolucoes;
    this.mensagens = mensagens;
    this.pedidos = pedidos;
    this.notificacoes = notificacoes;
  }

  /** Autor das mensagens do vendedor: a tela do cliente mostra o nome da loja. */
  public static final String PREFIXO_LOJA = "loja:";

  public record Caso(Long pedidoId, String numero, String tipo, String estado, String relato, LocalDateTime abertoEm,
      LocalDateTime responderAte, boolean atrasado, List<String> mensagens) {}

  @Transactional(readOnly = true)
  public List<Caso> casos(Vendedor v) {
    var ids = itens.pedidosDoVendedor(v.getId());
    if (ids.isEmpty()) return List.of();
    var meusItens = new HashSet<Long>();
    var numeros = new HashMap<Long, String>();
    for (Long id : ids) {
      itens.doVendedorNoPedido(id, v.getId()).forEach(i -> meusItens.add(i.getId()));
      pedidos.findById(id).ifPresent(p -> numeros.put(id, p.getNumero()));
    }
    var lista = new ArrayList<Caso>();
    for (var r : reclamacoes.findByPedidoIdInOrderByIdDesc(ids))
      lista.add(new Caso(r.pedidoId, numeros.get(r.pedidoId), "Não recebi o pedido", r.estado, r.relato, r.abertaEm,
          r.responderAte, r.isAtrasada(), conversa(r.pedidoId)));
    for (var d : devolucoes.findByPedidoIdInOrderByIdDesc(ids)) {
      if (!meusItens.contains(d.itemId)) continue; // devolução de item da LEVEL ou de outro vendedor
      lista.add(new Caso(d.pedidoId, numeros.get(d.pedidoId), "TROCA".equals(d.tipo) ? "Troca" : "Devolução", d.estado,
          d.quantidade + " unidade(s): " + d.motivo, null, null, false, conversa(d.pedidoId)));
    }
    lista.sort(Comparator.comparing(Caso::pedidoId).reversed());
    return lista;
  }

  private List<String> conversa(Long pedidoId) {
    return mensagens.findTop100ByPedidoIdAndPublicoTrueOrderByIdDesc(pedidoId).stream()
        .map(m -> (m.cliente ? "Cliente" : m.autor.startsWith(PREFIXO_LOJA) ? m.autor.substring(PREFIXO_LOJA.length()) : "Atendimento LEVEL")
            + ": " + m.mensagem).toList();
  }

  /** Resposta do vendedor no atendimento do pedido: o cliente vê com o nome da loja, a LEVEL acompanha. */
  @Transactional
  public void responder(Vendedor v, Long pedidoId, String mensagem) {
    if (itens.doVendedorNoPedido(pedidoId, v.getId()).isEmpty()) throw new IllegalArgumentException("Pedido não encontrado.");
    String limpo = mensagem == null ? "" : mensagem.strip();
    if (limpo.length() < 5 || limpo.length() > 2000) throw new IllegalArgumentException("Escreva de 5 a 2.000 caracteres.");
    var p = pedidos.findById(pedidoId).orElseThrow();
    var m = new PedidoAtendimento();
    m.pedidoId = pedidoId;
    m.chave = "loja-" + UUID.randomUUID();
    m.mensagem = limpo;
    m.autor = PREFIXO_LOJA + v.getNomeLoja();
    m.publico = true;
    m.cliente = false;
    mensagens.save(m);
    notificacoes.registrar(p.getUsuario().getId(), "Resposta de " + v.getNomeLoja(), "Pedido " + p.getNumero(), "/pedidos/" + pedidoId);
  }
}
