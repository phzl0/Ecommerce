package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.PedidoExpedicao;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.PedidoDevolucaoRepository;
import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.repository.PedidoReclamacaoRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.service.IndicadoresService.Taxa;
import com.paulo.ecommerce.service.RelatorioService.Periodo;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saúde da operação, no espírito da reputação do Mercado Livre: dos pedidos físicos pagos no
 * período, quantos atrasaram, foram cancelados, viraram reclamação ou voltaram. Só para o admin.
 */
@Service
public class SaudeLojaService {
  public record Saude(
      Periodo periodo, long pedidos, Taxa atrasados, Taxa cancelados, long canceladosPeloCliente,
      Taxa reclamados, Taxa devolvidos) {}

  private static final int LOTE = 500;

  private final PedidoRepository pedidos;
  private final PedidoExpedicaoRepository expedicoes;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoDevolucaoRepository devolucoes;
  private final FreteService frete;

  public SaudeLojaService(
      PedidoRepository pedidos, PedidoExpedicaoRepository expedicoes, PedidoReclamacaoRepository reclamacoes,
      PedidoDevolucaoRepository devolucoes, FreteService frete) {
    this.pedidos = pedidos;
    this.expedicoes = expedicoes;
    this.reclamacoes = reclamacoes;
    this.devolucoes = devolucoes;
    this.frete = frete;
  }

  @Transactional(readOnly = true)
  public Saude calcular(Periodo periodo) {
    List<Pedido> base = pedidos.doPeriodo(periodo.inicio().atStartOfDay(), periodo.fim().plusDays(1).atStartOfDay())
        .stream().filter(SaudeLojaService::vendaFisicaPaga).toList();
    var ids = base.stream().map(Pedido::getId).toList();
    Map<Long, PedidoExpedicao> envios = new HashMap<>();
    Set<Long> comReclamacao = new HashSet<>(), comDevolucao = new HashSet<>();
    for (int i = 0; i < ids.size(); i += LOTE) {
      var lote = ids.subList(i, Math.min(ids.size(), i + LOTE));
      expedicoes.findAllById(lote).forEach(e -> envios.put(e.pedidoId, e));
      comReclamacao.addAll(reclamacoes.pedidosComReclamacao(lote));
      comDevolucao.addAll(devolucoes.pedidosComDevolucao(lote));
    }

    int dias = frete.config().getDiasPostagem();
    LocalDate hoje = LocalDate.now();
    long atrasados = 0, comPrazo = 0, cancelados = 0, peloCliente = 0;
    for (Pedido p : base) {
      var e = envios.get(p.getId());
      LocalDate enviado = e == null || e.enviadoEm == null ? null : e.enviadoEm.toLocalDate();
      if (p.getStatus() == Pedido.Status.CANCELADO && enviado == null) {
        cancelados++;
        if (p.getCancelamentoSolicitadoEm() != null) peloCliente++;
        continue; // cancelado antes do envio não conta como atraso
      }
      LocalDate ate = PostagemService.prazo(PostagemService.liberadoEm(p), dias, hoje).postarAte();
      boolean atrasou = (enviado == null ? hoje : enviado).isAfter(ate);
      if (enviado != null || atrasou) comPrazo++; // ainda no prazo e não enviado: cedo para contar
      if (atrasou) atrasados++;
    }
    return new Saude(periodo, base.size(), new Taxa(atrasados, comPrazo), new Taxa(cancelados, base.size()),
        peloCliente, new Taxa(comReclamacao.size(), base.size()), new Taxa(comDevolucao.size(), base.size()));
  }

  private static boolean vendaFisicaPaga(Pedido p) {
    return !p.isRecompensa() && p.getPedidoOrigemId() == null && p.getTemporadaPasseId() == null
        && p.getPagamento() != null && p.getPagamento().getPagoEm() != null
        && p.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
  }
}
