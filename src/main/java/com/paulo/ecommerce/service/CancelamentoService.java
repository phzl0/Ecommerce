package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancelamento pedido pelo cliente depois do pagamento e antes do envio (padrão de marketplace).
 * O pedido sai da fila de envio e o reembolso total é pedido. Se a separação ainda não começou, o
 * reembolso é aprovado na hora; se já começou, a loja tem um prazo (dias úteis, em Configurações)
 * para confirmar ou recusar e, sem resposta, ele é aprovado automaticamente (decisão de 15/12/2026).
 * Com o reembolso confirmado o pedido é cancelado e o estoque volta (ver {@link ReembolsoService}).
 */
@Service
@Transactional
public class CancelamentoService {

  /**
   * @param confirmarAte último dia para a loja responder antes da aprovação automática
   * @param aprovado reembolso já aprovado (aguardando só o estorno no meio de pagamento)
   */
  public record Situacao(boolean podeCancelar, String bloqueio, BigDecimal valor, LocalDateTime solicitadoEm,
      java.time.LocalDate confirmarAte, boolean aprovado) {
    Situacao(boolean podeCancelar, String bloqueio, BigDecimal valor) { this(podeCancelar, bloqueio, valor, null, null, false); }
  }

  @org.springframework.beans.factory.annotation.Autowired private ConfiguracaoService configuracoes;
  @org.springframework.beans.factory.annotation.Autowired private PedidoReembolsoRepository pedidosReembolso;

  private final PedidoService pedidos;
  private final ReembolsoService reembolsos;
  private final ImpactoReembolsoService impactos;
  private final PedidoExpedicaoRepository expedicoes;
  private final DigitalEntregaRepository digitais;
  private final PedidoRepository repo;
  private final PedidoMovimentacaoRepository historico;
  private final EmailService email;

  public CancelamentoService(PedidoService pedidos, ReembolsoService reembolsos, ImpactoReembolsoService impactos,
      PedidoExpedicaoRepository expedicoes, DigitalEntregaRepository digitais, PedidoRepository repo,
      PedidoMovimentacaoRepository historico, EmailService email) {
    this.pedidos = pedidos; this.reembolsos = reembolsos; this.impactos = impactos; this.expedicoes = expedicoes;
    this.digitais = digitais; this.repo = repo; this.historico = historico; this.email = email;
  }

  /** O que o cliente vê no pedido: pode cancelar, por que não, quanto volta. */
  @Transactional(readOnly = true)
  public Situacao situacao(Pedido p) {
    if (p.getCancelamentoSolicitadoEm() != null && p.getStatus() != Pedido.Status.CANCELADO) {
      boolean aprovado = pedidosReembolso.findByPedidoIdOrderByIdDesc(p.getId()).stream()
          .anyMatch(r -> "PENDENTE".equals(r.estado) && r.aprovadoAutomaticoEm != null);
      return new Situacao(false, null, saldo(p), p.getCancelamentoSolicitadoEm(), aprovado ? null : confirmarAte(p), aprovado);
    }
    if (p.getStatus() != Pedido.Status.CONFIRMADO) return new Situacao(false, null, null);
    return new Situacao(bloqueio(p) == null, bloqueio(p), saldo(p));
  }

  /** Motivo para não aceitar o cancelamento, ou null se pode. */
  String bloqueio(Pedido p) {
    var pg = p.getPagamento();
    if (pg == null || pg.getStatus() != Pagamento.StatusPagamento.APROVADO || p.isRecompensa()
        || p.getPedidoOrigemId() != null || p.getTemporadaPasseId() != null || p.getTotal().signum() <= 0)
      return "Este pedido não pode ser cancelado por aqui. Fale com o atendimento do pedido.";
    var envio = expedicoes.findById(p.getId()).orElse(null);
    if (envio != null && Set.of("ENVIADO", "ENTREGUE").contains(envio.etapa))
      return "O pedido já foi enviado. Quando chegar, você pode pedir a devolução em até 7 dias.";
    if (digitais.findByPedidoIdOrderByIdAsc(p.getId()).stream().anyMatch(d -> "LIBERADO".equals(d.estado)))
      return "Códigos digitais já liberados não podem ser cancelados. Se o código não funcionar, fale com o atendimento.";
    if (repo.findByPedidoOrigemId(p.getId()).stream().anyMatch(o -> o.getStatus() != Pedido.Status.CANCELADO))
      return "Há uma troca em andamento neste pedido. Fale com o atendimento.";
    if (saldo(p).signum() <= 0) return "Não há valor a reembolsar neste pedido.";
    return null;
  }

  private static BigDecimal saldo(Pedido p) {
    return p.getTotal().subtract(p.getValorReembolsado()).max(BigDecimal.ZERO);
  }

  @Transactional(readOnly = true)
  public ImpactoReembolsoService.Aviso prever(Long id, String emailCliente) {
    var p = doCliente(pedidos.buscarPorIdDoUsuario(id, emailCliente), emailCliente);
    var motivo = bloqueio(p);
    if (motivo != null) throw new IllegalStateException(motivo);
    return impactos.prever(p, saldo(p));
  }

  /** Idempotente pela chave; o envio fica bloqueado a partir daqui. */
  public Long solicitar(Long id, String emailCliente, String motivo, String chave, String token, boolean ciente) {
    var p = doCliente(pedidos.bloquearPedidoParaConciliacao(id), emailCliente);
    if (p.getCancelamentoSolicitadoEm() != null) {
      return reembolsos.pendentes(id).stream().findFirst().orElse(null);
    }
    if (p.getStatus() != Pedido.Status.CONFIRMADO)
      throw new IllegalStateException("Só pedidos pagos e ainda não enviados podem ser cancelados aqui.");
    var bloqueio = bloqueio(p);
    if (bloqueio != null) throw new IllegalStateException(bloqueio);
    String texto = motivo == null || motivo.isBlank() ? "Sem motivo informado" : motivo.strip();
    if (texto.length() > 500) throw new IllegalArgumentException("Motivo com até 500 caracteres.");
    Long reembolso = reembolsos.solicitar(id, saldo(p), "Cancelamento pedido pelo cliente antes do envio: " + texto,
        chave, token, ciente, emailCliente);
    p.setCancelamentoSolicitado(LocalDateTime.now(), texto);
    repo.save(p);
    historico.save(new PedidoMovimentacao(id, p.getStatus(), "Cancelamento solicitado pelo cliente"));
    // Separação ainda não começou: nada a desfazer no estoque físico, o reembolso é aprovado na hora.
    if (!expedicoes.existsById(id)) reembolsos.aprovarAutomatico(id, reembolso, "Cancelamento antes da separação");
    // Se já foi cancelado (estorno simulado), o e-mail de pedido cancelado substitui o de solicitação.
    if (p.getStatus() != Pedido.Status.CANCELADO) email.enviarCancelamentoSolicitado(p);
    return reembolso;
  }

  /** Último dia útil para a loja responder; depois disso o reembolso é aprovado automaticamente. */
  java.time.LocalDate confirmarAte(Pedido p) {
    return FreteService.somarDiasUteis(p.getCancelamentoSolicitadoEm().toLocalDate(),
        configuracoes.loja().cancelamentoDiasConfirmar);
  }

  /** Pedidos com cancelamento pedido cujo prazo da loja já venceu. */
  @Transactional(readOnly = true)
  public List<Long> prazoVencido() {
    var hoje = java.time.LocalDate.now();
    return aguardandoReembolso().stream().filter(p -> hoje.isAfter(confirmarAte(p))).map(Pedido::getId).toList();
  }

  /** A loja não confirmou nem recusou no prazo: aprova os reembolsos pendentes do cancelamento. */
  public int aprovarVencido(Long id) {
    var p = pedidos.bloquearPedidoParaConciliacao(id);
    if (p.getCancelamentoSolicitadoEm() == null || p.getStatus() == Pedido.Status.CANCELADO
        || !java.time.LocalDate.now().isAfter(confirmarAte(p))) return 0;
    int aprovados = 0;
    for (Long r : reembolsos.pendentes(id))
      if (reembolsos.aprovarAutomatico(id, r, "Cancelamento sem resposta da loja no prazo")) aprovados++;
    return aprovados;
  }

  @Transactional(readOnly = true)
  public List<Pedido> aguardandoReembolso() {
    return repo.findTop100ByCancelamentoSolicitadoEmIsNotNullAndStatusNotOrderByCancelamentoSolicitadoEmAsc(
        Pedido.Status.CANCELADO);
  }

  private static Pedido doCliente(Pedido p, String emailCliente) {
    if (!p.getUsuario().getEmail().equalsIgnoreCase(emailCliente))
      throw new AccessDeniedException("Pedido pertence a outra conta.");
    return p;
  }
}
