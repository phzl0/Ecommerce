package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.PedidoAtendimento;
import com.paulo.ecommerce.model.PedidoReclamacao;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.PedidoAtendimentoRepository;
import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.repository.PedidoReclamacaoRepository;
import com.paulo.ecommerce.repository.PedidoReembolsoRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Não recebi meu pedido" (modelo Mercado Livre): passou a previsão de entrega e o pedido não chegou,
 * o cliente abre a reclamação; a loja tem um prazo curto para responder e resolve com reenvio,
 * reembolso ou entrega comprovada. Se o pacote chegar, o cliente confirma o recebimento e ela fecha.
 */
@Service
@Transactional
public class ReclamacaoService {
  /**
   * Prazos editáveis em /admin/configuracoes: dias úteis para a loja responder e, para pedidos
   * sem previsão gravada (antigos), dias corridos após o envio.
   */
  @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private EmailService emails;
  @org.springframework.beans.factory.annotation.Autowired private ConfiguracaoService configuracoes;

  @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private ReembolsoService reembolsoService;
  @org.springframework.beans.factory.annotation.Autowired @org.springframework.context.annotation.Lazy private ImpactoReembolsoService impactos;

  public int diasParaResponder() { return configuracoes.loja().reclamacaoDiasResposta; }

  /** Quando o reembolso é aprovado sozinho, se a loja não responder (prazo + dias configurados). */
  public LocalDateTime reembolsoAutomaticoEm(PedidoReclamacao r) {
    return r.responderAte.plusDays(configuracoes.loja().reclamacaoDiasReembolsoAuto);
  }

  /** Reclamações abertas que já passaram do prazo do reembolso automático. */
  @Transactional(readOnly = true)
  public List<Long> semRespostaVencidas() {
    var limite = LocalDateTime.now().minusDays(configuracoes.loja().reclamacaoDiasReembolsoAuto);
    return reclamacoes.findTop100ByEstadoAndResponderAteBeforeOrderByResponderAteAsc("ABERTA", limite)
        .stream().map(r -> r.id).toList();
  }

  /**
   * A loja não respondeu no prazo (decisão de 15/12/2026): o saldo do pedido é reembolsado
   * automaticamente e a reclamação fecha como "Reembolso". Idempotente.
   * @return true se fechou a reclamação agora
   */
  public boolean reembolsarSemResposta(Long id) {
    var atual = reclamacoes.findById(id).orElse(null);
    if (atual == null || !"ABERTA".equals(atual.estado)) return false;
    var p = pedidos.bloquearPedidoParaConciliacao(atual.pedidoId);
    var r = reclamacoes.findById(id).orElseThrow();
    if (!"ABERTA".equals(r.estado) || reembolsoAutomaticoEm(r).isAfter(LocalDateTime.now())) return false;
    var pg = p.getPagamento();
    if (p.isRecompensa() || p.getPedidoOrigemId() != null || pg == null
        || pg.getStatus() != com.paulo.ecommerce.model.Pagamento.StatusPagamento.APROVADO) return false;
    var pendentes = reembolsos.findByPedidoIdOrderByIdDesc(p.getId()).stream().filter(x -> "PENDENTE".equals(x.estado)).toList();
    var restante = p.getTotal().subtract(p.getValorReembolsado())
        .subtract(pendentes.stream().map(x -> x.valor).reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add));
    var ids = new java.util.ArrayList<>(pendentes.stream().map(x -> x.id).toList());
    if (restante.signum() > 0) {
      var aviso = impactos.prever(p, restante);
      ids.add(reembolsoService.solicitar(p.getId(), restante, "Reclamação #" + id + " (não recebi) sem resposta da loja no prazo",
          "reclamacao-auto-" + id, aviso.token(), true, ReembolsoService.AUTOMATICO));
    }
    for (Long reembolso : ids)
      reembolsoService.aprovarAutomatico(p.getId(), reembolso, "Reclamação \"não recebi\" #" + id + " sem resposta no prazo");
    fechar(p, r, "REEMBOLSO", "A loja não respondeu dentro do prazo. O reembolso total foi aprovado automaticamente "
        + "e o valor volta na mesma forma de pagamento.", ReembolsoService.AUTOMATICO);
    return true;
  }

  public record Resumo(LocalDate entregaAte, boolean podeAbrir, PedidoReclamacao aberta, List<PedidoReclamacao> historico) {}

  private final PedidoService pedidos;
  private final PedidoReclamacaoRepository reclamacoes;
  private final PedidoExpedicaoRepository expedicoes;
  private final PedidoReembolsoRepository reembolsos;
  private final PedidoAtendimentoRepository mensagens;
  private final ExpedicaoService expedicao;
  private final NotificacaoService notificacoes;

  public ReclamacaoService(PedidoService pedidos, PedidoReclamacaoRepository reclamacoes,
      PedidoExpedicaoRepository expedicoes, PedidoReembolsoRepository reembolsos,
      PedidoAtendimentoRepository mensagens, ExpedicaoService expedicao, NotificacaoService notificacoes) {
    this.pedidos = pedidos;
    this.reclamacoes = reclamacoes;
    this.expedicoes = expedicoes;
    this.reembolsos = reembolsos;
    this.mensagens = mensagens;
    this.expedicao = expedicao;
    this.notificacoes = notificacoes;
  }

  /** Último dia da previsão de entrega; null se o pedido não tem entrega física em andamento. */
  public LocalDate entregaAte(Pedido p) {
    boolean fisico = p.getTemporadaPasseId() == null && p.getItens() != null
        && p.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
    if (!fisico) return null;
    var pg = p.getPagamento();
    if (p.getPrazoEntregaMax() != null && pg != null && pg.getPagoEm() != null)
      return FreteService.somarDiasUteis(FreteService.inicioContagem(p), p.getPrazoEntregaMax());
    var envio = expedicoes.findById(p.getId()).orElse(null);
    if (envio != null && envio.enviadoEm != null) return envio.enviadoEm.toLocalDate().plusDays(configuracoes.loja().reclamacaoDiasSemPrevisao);
    return null;
  }

  static boolean podeAbrir(Pedido.Status status, LocalDate entregaAte, LocalDate hoje) {
    return Set.of(Pedido.Status.CONFIRMADO, Pedido.Status.ENVIADO).contains(status)
        && entregaAte != null && hoje.isAfter(entregaAte);
  }

  @Transactional(readOnly = true)
  public Resumo resumo(Pedido p) {
    var aberta = reclamacoes.findFirstByPedidoIdAndEstado(p.getId(), "ABERTA").orElse(null);
    LocalDate ate = entregaAte(p);
    return new Resumo(ate, aberta == null && podeAbrir(p.getStatus(), ate, LocalDate.now()), aberta,
        reclamacoes.findByPedidoIdOrderByIdDesc(p.getId()));
  }

  public Long abrir(Long pedidoId, String email, String relato, String chave) {
    var p = pedidos.bloquearPedido(pedidoId);
    if (!p.getUsuario().getEmail().equalsIgnoreCase(email)) throw new AccessDeniedException("Pedido pertence a outra conta.");
    validar(chave, 8, 80, "identificador");
    validar(relato, 10, 1000, "relato");
    var existente = reclamacoes.findByPedidoIdAndChave(pedidoId, chave);
    if (existente.isPresent()) return existente.get().id;
    var aberta = reclamacoes.findFirstByPedidoIdAndEstado(pedidoId, "ABERTA");
    if (aberta.isPresent()) return aberta.get().id;
    LocalDate ate = entregaAte(p);
    if (!podeAbrir(p.getStatus(), ate, LocalDate.now()))
      throw new IllegalStateException(ate == null || !Set.of(Pedido.Status.CONFIRMADO, Pedido.Status.ENVIADO).contains(p.getStatus())
          ? "Este pedido não tem uma entrega em andamento. Para outros casos, use o atendimento."
          : "A previsão de entrega vai até " + ate.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
              + ". Se não chegar até lá, você poderá abrir a reclamação aqui.");
    var r = new PedidoReclamacao();
    r.pedidoId = pedidoId;
    r.relato = relato.strip();
    r.chave = chave;
    r.responderAte = FreteService.somarDiasUteis(LocalDate.now(), diasParaResponder()).atTime(LocalTime.of(23, 59));
    reclamacoes.save(r);
    mensagem(p, "Reclamação aberta: não recebi o pedido.\n" + r.relato, "REC:" + r.id + ":ABERTA", "Cliente", true);
    notificacoes.registrar(p.getUsuario().getId(), "Reclamação recebida",
        "Pedido " + p.getNumero() + ": respondemos até " + r.responderAte.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM")),
        "/pedidos/" + p.getId());
    return r.id;
  }

  /** Loja resolve: REENVIO (novo envio), REEMBOLSO (precisa de reembolso registrado) ou ENTREGUE (comprovada). */
  public void resolver(Long pedidoId, Long id, String resolucao, String resposta, String admin) {
    var p = pedidos.bloquearPedido(pedidoId);
    var r = reclamacoes.findById(id).filter(x -> x.pedidoId.equals(pedidoId))
        .orElseThrow(() -> new IllegalArgumentException("Reclamação não pertence ao pedido."));
    if (!"ABERTA".equals(r.estado)) return;
    validar(resposta, 10, 1000, "resposta ao cliente");
    switch (resolucao) {
      case "REENVIO" -> {}
      case "REEMBOLSO" -> {
        if (reembolsos.findByPedidoIdOrderByIdDesc(pedidoId).stream().noneMatch(x -> !"CANCELADO".equals(x.estado)))
          throw new IllegalStateException("Registre o reembolso do pedido antes de encerrar a reclamação como reembolsada.");
      }
      case "ENTREGUE" -> {
        if (p.getStatus() != Pedido.Status.ENVIADO && p.getStatus() != Pedido.Status.ENTREGUE)
          throw new IllegalStateException("Só pedidos enviados podem ter a entrega comprovada.");
        expedicao.entregar(pedidoId);
      }
      default -> throw new IllegalArgumentException("Escolha reenvio, reembolso ou entrega comprovada.");
    }
    fechar(p, r, resolucao, resposta.strip(), admin);
  }

  /** O cliente confirmou o recebimento: a reclamação aberta, se houver, fecha sozinha. */
  public void pedidoRecebido(Pedido p) {
    reclamacoes.findFirstByPedidoIdAndEstado(p.getId(), "ABERTA")
        .ifPresent(r -> fechar(p, r, "RECEBIDO", "Você confirmou o recebimento do pedido.", "Cliente"));
  }

  @Transactional(readOnly = true)
  public List<PedidoReclamacao> abertas() {
    return reclamacoes.findTop100ByEstadoOrderByResponderAteAsc("ABERTA");
  }

  public static Map<String, String> rotulos() {
    var m = new LinkedHashMap<String, String>();
    m.put("REENVIO", "Reenviamos o pedido");
    m.put("REEMBOLSO", "Reembolso");
    m.put("ENTREGUE", "Entrega comprovada");
    m.put("RECEBIDO", "Cliente recebeu");
    return m;
  }

  private void fechar(Pedido p, PedidoReclamacao r, String resolucao, String resposta, String autor) {
    r.estado = "RESOLVIDA";
    r.resolucao = resolucao;
    r.resposta = resposta;
    r.resolvidaEm = LocalDateTime.now();
    r.resolvidaPor = autor;
    if (!"RECEBIDO".equals(resolucao)) {
      mensagem(p, "Reclamação #" + r.id + " · " + rotulos().get(resolucao) + "\n" + resposta,
          "REC:" + r.id + ":" + resolucao, autor, false);
      notificacoes.registrar(p.getUsuario().getId(), "Resposta à sua reclamação",
          "Pedido " + p.getNumero() + ": " + rotulos().get(resolucao), "/pedidos/" + p.getId());
      emails.enviarRespostaAtendimento(p, "Resposta à sua reclamação", rotulos().get(resolucao) + "\n" + resposta);
    }
  }

  private void mensagem(Pedido p, String texto, String chave, String autor, boolean doCliente) {
    if (mensagens.findByPedidoIdAndChave(p.getId(), chave).isPresent()) return;
    var m = new PedidoAtendimento();
    m.pedidoId = p.getId();
    m.chave = chave;
    m.mensagem = texto.length() > 2000 ? texto.substring(0, 2000) : texto;
    m.autor = autor;
    m.publico = true;
    m.cliente = doCliente;
    mensagens.save(m);
  }

  private static void validar(String v, int min, int max, String campo) {
    if (v == null || v.strip().length() < min || v.length() > max)
      throw new IllegalArgumentException("Confira o campo " + campo + " (" + min + " a " + max + " caracteres).");
  }
}
