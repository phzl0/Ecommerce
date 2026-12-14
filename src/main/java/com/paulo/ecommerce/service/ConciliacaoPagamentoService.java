package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.PagamentoDivergenteException;
import com.paulo.ecommerce.model.PagamentoDivergencia;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.PagamentoDivergenciaRepository;
import com.paulo.ecommerce.repository.PedidoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Processa notificações de pagamento separando dois casos:
 *
 * <ul>
 *   <li>falha temporária ao consultar o provedor: a exceção sobe e o webhook responde 503, para o
 *       provedor repetir;
 *   <li>pagamento que não pode ser aplicado ao pedido: vira uma divergência registrada, os admins
 *       são avisados e o webhook responde 200, para o provedor parar de repetir.
 * </ul>
 *
 * <p>Esta classe não é transacional de propósito: a transação de {@link
 * PagamentoService#processarWebhook} é desfeita antes de a divergência ser gravada na sua própria
 * transação.
 */
@Service
public class ConciliacaoPagamentoService {
  private static final Logger log = LoggerFactory.getLogger(ConciliacaoPagamentoService.class);

  public enum Resultado { PROCESSADO, DIVERGENTE }

  private final PagamentoService pagamentos;
  private final PagamentoDivergenciaRepository divergencias;
  private final UsuarioRepository usuarios;
  private final NotificacaoService notificacoes;
  private final TransactionTemplate transacao;
  @org.springframework.beans.factory.annotation.Autowired private PedidoRepository pedidos;

  public ConciliacaoPagamentoService(
      PagamentoService pagamentos,
      PagamentoDivergenciaRepository divergencias,
      UsuarioRepository usuarios,
      NotificacaoService notificacoes,
      PlatformTransactionManager transactionManager) {
    this.pagamentos = pagamentos;
    this.divergencias = divergencias;
    this.usuarios = usuarios;
    this.notificacoes = notificacoes;
    this.transacao = new TransactionTemplate(transactionManager);
  }

  public Resultado processar(String paymentId) {
    try {
      pagamentos.processarWebhook(paymentId, "payment");
      return Resultado.PROCESSADO;
    } catch (PagamentoDivergenteException divergencia) {
      registrar(divergencia);
      return Resultado.DIVERGENTE;
    }
  }

  private void registrar(PagamentoDivergenteException e) {
    log.warn(
        "Pagamento {} exige conciliação manual (pedido {}): {}",
        e.getPaymentId(), e.getPedidoId(), e.getMessage());
    try {
      transacao.executeWithoutResult(status -> gravar(e));
    } catch (DataIntegrityViolationException corrida) {
      // Outra notificação do mesmo pagamento gravou a divergência ao mesmo tempo.
      transacao.executeWithoutResult(status -> gravar(e));
    }
  }

  private void gravar(PagamentoDivergenteException e) {
    LocalDateTime agora = LocalDateTime.now();
    var existente = divergencias.findByMpPaymentId(e.getPaymentId());
    PagamentoDivergencia d = existente.orElseGet(PagamentoDivergencia::new);
    boolean nova = existente.isEmpty();
    boolean reaberta = !nova && d.resolvida && !limitar(e.getMessage(), 300).equals(d.motivo);
    if (nova) {
      d.mpPaymentId = e.getPaymentId();
      d.criadoEm = agora;
    } else {
      d.ocorrencias++;
    }
    d.pedidoId = e.getPedidoId();
    d.statusProvedor = limitar(e.getStatusProvedor(), 40);
    d.valor = e.getValor();
    d.moeda = limitar(e.getMoeda(), 10);
    d.motivo = limitar(e.getMessage(), 300);
    d.ultimaOcorrenciaEm = agora;
    if (reaberta) {
      d.resolvida = false;
      d.resolvidaEm = null;
      d.resolvidaPor = null;
      d.observacaoResolucao = null;
    }
    divergencias.saveAndFlush(d);
    if (nova || reaberta) avisarAdmins(d);
    if (nova) avisarCliente(d);
  }

  /**
   * Avisa o dono do pedido uma única vez por pagamento, sem expor o motivo interno. Se o pedido não
   * foi encontrado, não há a quem avisar.
   */
  private void avisarCliente(PagamentoDivergencia d) {
    if (d.pedidoId == null) return;
    var pedido = pedidos.findById(d.pedidoId).orElse(null);
    if (pedido == null || pedido.getUsuario() == null) return;
    String numero = pedido.getNumero() == null ? "#" + pedido.getId() : pedido.getNumero();
    String mensagem =
        "approved".equals(d.statusProvedor)
            ? "Recebemos seu pagamento do pedido " + numero + ", mas ele precisa de uma conferência"
                + " da nossa equipe. Não pague de novo: vamos verificar e te avisar por aqui."
            : "Recebemos uma atualização do pagamento do pedido " + numero + " que precisa de uma"
                + " conferência da nossa equipe. Vamos verificar e te avisar por aqui.";
    notificacoes.registrar(
        pedido.getUsuario().getId(), "Pagamento em conferência", mensagem, "/pedidos/" + pedido.getId());
  }

  private void avisarAdmins(PagamentoDivergencia d) {
    String mensagem =
        "Pagamento " + d.mpPaymentId
            + (d.pedidoId == null ? "" : " do pedido #" + d.pedidoId)
            + ": " + d.motivo;
    for (Usuario admin : usuarios.findByRole(Usuario.Role.ADMIN)) {
      notificacoes.registrar(
          admin.getId(), "Pagamento exige conciliação", limitar(mensagem, 300), "/admin/pedidos#conciliacao");
    }
  }

  public List<PagamentoDivergencia> abertas() {
    return divergencias.findTop50ByResolvidaFalseOrderByUltimaOcorrenciaEmDesc();
  }

  public long totalAbertas() {
    return divergencias.countByResolvidaFalse();
  }

  public void resolver(Long id, String admin, String observacao) {
    String nota = observacao == null ? "" : observacao.strip();
    if (nota.length() < 5 || nota.length() > 500)
      throw new IllegalArgumentException(
          "Descreva como a divergência foi resolvida (5 a 500 caracteres).");
    transacao.executeWithoutResult(
        status -> {
          PagamentoDivergencia d =
              divergencias
                  .findById(id)
                  .orElseThrow(() -> new IllegalArgumentException("Divergência não encontrada."));
          if (d.resolvida) throw new IllegalArgumentException("Esta divergência já foi resolvida.");
          d.resolvida = true;
          d.resolvidaEm = LocalDateTime.now();
          d.resolvidaPor = admin;
          d.observacaoResolucao = nota;
          divergencias.save(d);
        });
  }

  private static String limitar(String texto, int max) {
    if (texto == null) return null;
    return texto.length() <= max ? texto : texto.substring(0, max);
  }
}
