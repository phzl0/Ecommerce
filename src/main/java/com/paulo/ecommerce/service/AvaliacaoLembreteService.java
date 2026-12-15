package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.repository.PedidoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * E-mail extra de avaliação (decisões de 15/12/2026), no máximo um por pedido:
 * <ul>
 *   <li>pedido físico: lembrete N dias após a entrega, só se ainda falta avaliar algum produto;</li>
 *   <li>pedido só digital (nunca vira "Entregue"): pedido de avaliação N dias após liberar o código.</li>
 * </ul>
 * Pedidos mais antigos que a janela de {@link #JANELA_DIAS} dias são ignorados, para não disparar
 * e-mails sobre compras antigas quando o recurso é ligado ou o prazo é alterado.
 */
@Service
@Transactional
public class AvaliacaoLembreteService {
  static final int JANELA_DIAS = 30;

  private final PedidoRepository repo;
  private final AvaliacaoService avaliacoes;
  private final ConfiguracaoService configuracoes;
  private final EmailService email;

  public AvaliacaoLembreteService(PedidoRepository repo, AvaliacaoService avaliacoes,
      ConfiguracaoService configuracoes, EmailService email) {
    this.repo = repo; this.avaliacoes = avaliacoes; this.configuracoes = configuracoes; this.email = email;
  }

  @Transactional(readOnly = true)
  public List<Long> lembretesDevidos() {
    var ate = LocalDateTime.now().minusDays(configuracoes.loja().avaliacaoLembreteDias);
    return repo.paraLembreteAvaliacao(ate.minusDays(JANELA_DIAS), ate, PageRequest.of(0, 100));
  }

  @Transactional(readOnly = true)
  public List<Long> digitaisDevidos() {
    var ate = LocalDateTime.now().minusDays(configuracoes.loja().avaliacaoDigitalDias);
    return repo.paraAvaliacaoDigital(ate.minusDays(JANELA_DIAS), ate, PageRequest.of(0, 100));
  }

  /**
   * Envia (se ainda falta avaliar) e marca o pedido como tratado. Idempotente.
   * @return true se o e-mail foi enviado
   */
  public boolean enviar(Long pedidoId) {
    Pedido p = repo.findById(pedidoId).orElse(null);
    if (p == null || p.getAvaliacaoLembradaEm() != null) return false;
    p.setAvaliacaoLembradaEm(LocalDateTime.now());
    repo.save(p);
    if (p.getCancelamentoSolicitadoEm() != null) return false;
    var faltam = avaliacoes.doPedido(p).stream().filter(i -> i.nota() == null).map(AvaliacaoService.ItemAvaliacao::nome).toList();
    if (faltam.isEmpty()) return false;
    email.enviarPedidoAvaliacao(p, faltam, p.getStatus() != Pedido.Status.ENTREGUE);
    return true;
  }
}
