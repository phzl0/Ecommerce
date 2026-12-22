package com.paulo.ecommerce.service;

import com.mercadopago.client.preference.*;
import com.mercadopago.exceptions.*;
import com.mercadopago.resources.preference.Preference;
import com.paulo.ecommerce.exception.PagamentoDivergenteException;
import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.model.Pagamento.*;
import com.paulo.ecommerce.repository.PagamentoRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PagamentoService {
  @org.springframework.beans.factory.annotation.Autowired private FidelidadeService fidelidade;

  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(PagamentoService.class);
  @org.springframework.beans.factory.annotation.Autowired private FormaPagamentoService formas;
  private final PagamentoRepository pagamentoRepository;
  private final PedidoService pedidoService;
  private final EmailService emailService;
  private final PasseService passeService;
  private final EventoSemanalService eventos;
  private final org.springframework.core.env.Environment environment;

  @Value("${app.url:http://localhost:8080}")
  private String appUrl;

  @org.springframework.beans.factory.annotation.Autowired private ImpactoReembolsoService impactosReembolso;
  @Value("${app.payments.enabled:false}")
  private boolean paymentsEnabled;

  @Value("${app.payments.live-mode:false}")
  private boolean liveMode;

  @Value("${app.payments.collector-id:}")
  private String collectorId;

  @Value("${mercadopago.access-token:}")
  private String accessToken;

  private String nomeNaFatura = "LEVEL";

  /** Nome que aparece na fatura do cartão (P1.4). Configurável por PAYMENT_STATEMENT_DESCRIPTOR. */
  @Value("${app.payments.statement-descriptor:LEVEL}")
  void setNomeNaFatura(String valor) {
    nomeNaFatura = nomeNaFatura(valor);
  }

  /**
   * As bandeiras exibem até 22 caracteres; usamos só letras sem acento, números, espaço, ponto e
   * hífen para não ser recusado ou cortado de forma estranha. Valor inválido impede a subida.
   */
  public static String nomeNaFatura(String valor) {
    String v = valor == null ? "" : valor.strip().toUpperCase(java.util.Locale.ROOT);
    if (!v.matches("[A-Z0-9][A-Z0-9 .-]{0,21}"))
      throw new IllegalStateException(
          "app.payments.statement-descriptor precisa ter de 1 a 22 caracteres: letras sem acento, números, espaço, ponto ou hífen.");
    return v;
  }

  public String getNomeNaFatura() {
    return nomeNaFatura;
  }

  public PagamentoService(
      PagamentoRepository pagamentoRepository,
      PedidoService pedidoService,
      EmailService emailService,
      PasseService passeService,
      EventoSemanalService eventos,
      org.springframework.core.env.Environment environment) {
    this.pagamentoRepository = pagamentoRepository;
    this.pedidoService = pedidoService;
    this.emailService = emailService;
    this.passeService = passeService;
    this.eventos = eventos;
    this.environment = environment;
  }

  public java.util.Map<String, Boolean> configuracaoPublica() {
    return java.util.Map.of(
        "enabled",
        paymentsEnabled
            && accessToken != null
            && !accessToken.isBlank()
            && collectorId != null
            && !collectorId.isBlank(),
        "liveMode",
        liveMode);
  }

  @Transactional
  public String criarPreferencia(Long pedidoId) throws MPException, MPApiException {
    if (!paymentsEnabled) {
      throw new IllegalStateException("Pagamentos desativados neste ambiente.");
    }
    if (accessToken.isBlank() || collectorId.isBlank())
      throw new IllegalStateException(
          "Configure as credenciais e a conta recebedora do pagamento.");
    Pedido pedido = pedidoService.bloquearPedido(pedidoId);
    if (pedido.getDataPedido().isBefore(LocalDateTime.now().minusHours(24)))
      throw new IllegalStateException("A reserva deste pedido expirou. Faça um novo pedido.");
    if (pedido.getStatus() != Pedido.Status.PENDENTE)
      throw new IllegalStateException("Este pedido não está disponível para pagamento.");

    Pagamento pagamento = pagamentoRepository.findByPedidoId(pedidoId).orElse(new Pagamento());

    if (pagamento.getStatus() == StatusPagamento.APROVADO
        || pagamento.getStatus() == StatusPagamento.REEMBOLSADO)
      throw new IllegalStateException("Este pagamento já foi concluído.");
    if (pagamento.getCheckoutUrl() != null && pagamento.getMpPreferenceId() != null)
      return pagamento.getCheckoutUrl();
    pagamento.setPedido(pedido);
    pagamento.setValor(pedido.getTotal());
    pagamento.setStatus(StatusPagamento.PENDENTE);
    pagamentoRepository.save(pagamento);

    List<PreferenceItemRequest> itens =
        pedido.getItens().stream()
            .map(
                item ->
                    PreferenceItemRequest.builder()
                        .title(item.getNomeSnapshot())
                        .quantity(item.getQuantidade())
                        .unitPrice(item.getPrecoUnitario())
                        .currencyId("BRL")
                        .build())
            .toList();

    if (pedido.getDesconto().signum() > 0)
      itens =
          List.of(
              PreferenceItemRequest.builder()
                  .title("Produtos do pedido " + pedido.getNumero())
                  .quantity(1)
                  .unitPrice(pedido.getSubtotal().subtract(pedido.getDesconto()))
                  .currencyId("BRL")
                  .build());
    PreferenceBackUrlsRequest backUrls =
        PreferenceBackUrlsRequest.builder()
            .success(appUrl + "/pagamento/sucesso")
            .failure(appUrl + "/pagamento/falha")
            .pending(appUrl + "/pagamento/pendente")
            .build();

    PreferencePayerRequest payer =
        PreferencePayerRequest.builder().email(pedido.getUsuario().getEmail()).build();

    PreferenceRequest preferenceRequest =
        PreferenceRequest.builder()
            .items(itens)
            .shipments(
                PreferenceShipmentsRequest.builder()
                    .mode("not_specified")
                    .cost(pedido.getFrete())
                    .build())
            // Boleto fora por enquanto (decisão de 14/12/2026): compensa em até 3 dias úteis e a
            // reserva do pedido dura 24 h. Só Pix e cartão.
            .paymentMethods(
                PreferencePaymentMethodsRequest.builder()
                    // "Em até 12x" na vitrine; os juros são do cliente e aparecem no Mercado Pago.
                    .installments(12)
                    .excludedPaymentTypes(tiposExcluidos(pedido).stream()
                        .map(t -> PreferencePaymentTypeRequest.builder().id(t).build()).toList())
                    .build())
            .expires(true)
            .expirationDateTo(
                pedido
                    .getDataPedido()
                    .atZone(java.time.ZoneId.systemDefault())
                    .plusHours(24)
                    .toOffsetDateTime())
            .payer(payer)
            .backUrls(backUrls)
            .autoReturn("approved")
            .externalReference(String.valueOf(pedidoId))
            .notificationUrl(appUrl + "/pagamento/webhook")
            .statementDescriptor(nomeNaFatura)
            .build();

    Preference preference = criarNoProvedor(preferenceRequest);

    pagamento.setCheckoutUrl(
        liveMode ? preference.getInitPoint() : preference.getSandboxInitPoint());
    pagamento.setMpPreferenceId(preference.getId());
    pagamentoRepository.save(pagamento);

    return liveMode ? preference.getInitPoint() : preference.getSandboxInitPoint();
  }

  public Pagamento buscarPorPreferenceId(String preferenceId) {
    return pagamentoRepository
        .findByMpPreferenceId(preferenceId)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Pagamento", 0L));
  }

  /**
   * Aplica ao pedido o estado atual de um pagamento consultado no provedor.
   *
   * <p>Lança {@link PagamentoDivergenteException} quando o provedor confirma dinheiro (aprovação ou
   * estorno) que não pode ser aplicado ao pedido; repetir a notificação não resolve esses casos.
   * Lança {@link IllegalStateException} apenas para falhas temporárias ou pagamentos desativados.
   */
  @Transactional
  public void processarWebhook(String paymentId, String type) {
    if (!paymentsEnabled || !"payment".equals(type))
      throw new IllegalStateException("Pagamentos não disponíveis.");
    long idProvedor;
    try {
      idProvedor = Long.parseLong(paymentId);
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException("ID de pagamento inválido.");
    }
    com.mercadopago.resources.payment.Payment mp;
    try {
      mp = consultarPagamento(idProvedor);
    } catch (com.mercadopago.exceptions.MPException | com.mercadopago.exceptions.MPApiException e) {
      throw new IllegalStateException(
          "Não foi possível consultar o pagamento; a notificação precisa ser repetida.", e);
    }
    String status = mp.getStatus() == null ? "" : mp.getStatus();
    boolean movimentaDinheiro =
        status.equals("approved") || status.equals("refunded") || status.equals("charged_back");
    Long pedidoId = pedidoDoPagamento(mp);
    if (pedidoId == null) {
      if (movimentaDinheiro) throw divergencia("Pagamento sem pedido válido na referência.", paymentId, null, mp);
      return;
    }
    Pedido pedido;
    Pagamento pagamento;
    try {
      pedido = pedidoService.bloquearPedidoParaConciliacao(pedidoId);
      pagamento = pagamentoRepository.findByPedidoId(pedidoId).orElseThrow();
    } catch (RecursoNaoEncontradoException | java.util.NoSuchElementException e) {
      if (movimentaDinheiro)
        throw divergencia("Pedido ou tentativa de pagamento não encontrados.", paymentId, pedidoId, mp);
      return;
    }
    if (!"BRL".equals(mp.getCurrencyId())
        || mp.getTransactionAmount() == null
        || mp.getTransactionAmount().compareTo(pedido.getTotal()) != 0
        || !collectorId.equals(String.valueOf(mp.getCollectorId()))
        || !Boolean.valueOf(liveMode).equals(mp.isLiveMode())) {
      if (movimentaDinheiro)
        throw divergencia(
            "O pagamento não corresponde ao valor, moeda, recebedor ou ambiente do pedido.",
            paymentId, pedidoId, mp);
      return;
    }
    if (pagamento.getMpPaymentId() != null
        && !pagamento.getMpPaymentId().equals(paymentId)
        && pagamento.getStatus() == StatusPagamento.APROVADO) {
      if (movimentaDinheiro)
        throw divergencia(
            "Outro pagamento já foi aprovado para este pedido (possível cobrança em duplicidade).",
            paymentId, pedidoId, mp);
      return;
    }
    switch (status) {
      case "approved" -> {
        if (pagamento.getStatus() == StatusPagamento.APROVADO) return;
        if (pedido.getDataPedido().isBefore(LocalDateTime.now().minusHours(24)))
          throw divergencia(
              "Pagamento aprovado depois que a reserva do pedido expirou.", paymentId, pedidoId, mp);
        if (pedido.getStatus() != Pedido.Status.PENDENTE)
          throw divergencia(
              "Pagamento aprovado com o pedido já " + pedido.getStatus().name().toLowerCase(java.util.Locale.ROOT) + ".",
              paymentId, pedidoId, mp);
        if (pedido.getTemporadaPasseId() != null) {
          try {
            passeService.validarTemporadaCompra(pedido.getTemporadaPasseId());
          } catch (IllegalStateException e) {
            throw divergencia(e.getMessage(), paymentId, pedidoId, mp);
          }
        }
        pagamento.setMpPaymentId(paymentId);
        confirmar(pedido, pagamento);
      }
      case "refunded", "charged_back" -> {
        if (pagamento.getStatus() == StatusPagamento.REEMBOLSADO) return;
        if (pagamento.getMpPaymentId() != null && !pagamento.getMpPaymentId().equals(paymentId))
          throw divergencia("Estorno de uma tentativa de pagamento diferente da registrada.", paymentId, pedidoId, mp);
        var restante=pedido.getTotal().subtract(pedido.getValorReembolsado());
        var aviso=impactosReembolso.prever(pedido,restante);
        impactosReembolso.aplicar(pedido,restante,aviso.token());
        pedido.setValorReembolsado(pedido.getTotal());
        pagamento.setStatus(StatusPagamento.REEMBOLSADO);
        if (pedido.getStatus() != Pedido.Status.CANCELADO)
          pedidoService.atualizarStatus(pedidoId, Pedido.Status.CANCELADO);

      }
      case "rejected" -> {
        if (pagamento.getStatus() != StatusPagamento.APROVADO
            && pagamento.getStatus() != StatusPagamento.REEMBOLSADO)
          pagamento.setStatus(StatusPagamento.RECUSADO);
      }
      case "cancelled" -> {
        if (pagamento.getStatus() != StatusPagamento.APROVADO
            && pagamento.getStatus() != StatusPagamento.REEMBOLSADO)
          pagamento.setStatus(StatusPagamento.CANCELADO);
      }
      default -> {
        /* Do not regress an approved payment on an old pending event. */
      }
    }
    pagamentoRepository.save(pagamento);
  }

  private static Long pedidoDoPagamento(com.mercadopago.resources.payment.Payment mp) {
    String referencia = mp.getExternalReference();
    if (referencia == null || !referencia.matches("[0-9]{1,18}")) return null;
    return Long.parseLong(referencia);
  }

  private static PagamentoDivergenteException divergencia(
      String motivo, String paymentId, Long pedidoId, com.mercadopago.resources.payment.Payment mp) {
    return new PagamentoDivergenteException(
        motivo, paymentId, pedidoId, mp.getStatus(), mp.getTransactionAmount(), mp.getCurrencyId());
  }

  /** Pagamento real (Mercado Pago) ligado. */
  public boolean pagamentosAtivos() {
    return paymentsEnabled;
  }

  public boolean simulacaoDisponivel() {
    return !paymentsEnabled && environment.matchesProfiles("local & !prod")
        && environment.getProperty("app.local-demo-enabled", Boolean.class, false);
  }

  @Transactional
  public void simularAprovacao(Long pedidoId) {
    if (!simulacaoDisponivel()) throw new IllegalStateException("Simulação indisponível.");
    Pedido pedido = pedidoService.bloquearPedidoParaConciliacao(pedidoId);
    if (pedido.getStatus() != Pedido.Status.PENDENTE
        || pedido.getDataPedido().isBefore(LocalDateTime.now().minusHours(24)))
      throw new IllegalStateException("O pedido não tem uma reserva válida para simular.");
    if (pagamentoRepository.findByPedidoId(pedidoId).isPresent())
      throw new IllegalStateException("Este pedido já possui uma tentativa de pagamento.");
    Pagamento pagamento = new Pagamento();
    pagamento.setPedido(pedido);
    pagamento.setMetodo(MetodoPagamento.PIX);
    pagamento.setValor(pedido.getTotal());
    pedido.setPagamento(pagamento);
    confirmar(pedido, pagamento);
  }

  private void confirmar(Pedido pedido, Pagamento pagamento) {
    if (pedido.getTemporadaPasseId() != null) passeService.validarTemporadaCompra(pedido.getTemporadaPasseId());
    pagamento.setStatus(StatusPagamento.APROVADO);
    pagamento.setPagoEm(LocalDateTime.now());
    pagamentoRepository.save(pagamento);
    pedidoService.atualizarStatus(pedido.getId(), Pedido.Status.CONFIRMADO);
    fidelidade.compra(pedido);
    if (pedido.getTemporadaPasseId() == null) {
      var valor = pedido.getSubtotal().subtract(pedido.getDesconto());
      int extra=pedido.getItens()==null?0:Math.toIntExact(pedido.getItens().stream().mapToLong(i->(long)i.getXpExtraSnapshot()*i.getQuantidade()).sum());
      if(extra>0)passeService.registrarXpCompraAprovada(pedido.getUsuario().getEmail(),pedido.getId(),valor,extra);
      else passeService.registrarXpCompraAprovada(pedido.getUsuario().getEmail(), pedido.getId(), valor);
      eventos.notificarMeta(pedido.getUsuario().getId(), pagamento.getPagoEm(), valor);
    }
  }

  public Pagamento buscarPorPedido(Long pedidoId) {
    return pagamentoRepository
        .findByPedidoId(pedidoId)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Pagamento", pedidoId));
  }

  @Transactional
  public String iniciarFluxoPagamento(Long pedidoId, MetodoPagamento metodoPagamento) {
    Pedido pedido = pedidoService.buscarPorId(pedidoId);
    if (pedido.isRecompensa() || pedido.getPedidoOrigemId() != null)
      throw new IllegalStateException("Recompensas não exigem pagamento.");
    if (!paymentsEnabled) return "/pedidos/" + pedidoId + "?paymentsDisabled=true";
    try {
      Pagamento pagamento =
          pagamentoRepository
              .findByPedidoId(pedidoId)
              .orElseGet(
                  () -> {
                    Pagamento novo = new Pagamento();
                    novo.setPedido(pedido);
                    return novo;
                  });

      pagamento.setMetodo(pedido.somentePix() ? MetodoPagamento.PIX : metodoPagamento);
      pagamento.setValor(pedido.getTotal());

      pagamentoRepository.save(pagamento);

      return criarPreferencia(pedidoId);

    } catch (MPException | MPApiException e) {
      throw new IllegalStateException(
          "Não foi possível abrir o pagamento. Seu pedido está salvo para nova tentativa.", e);
    }
  }

  /**
   * Pix ou cartão num pedido pendente. Muda os valores do pedido quando o preço do Pix é diferente, e
   * então o link de pagamento anterior deixa de valer. Null mantém a forma atual.
   */
  @Transactional
  public void trocarForma(Long pedidoId, MetodoPagamento metodo) {
    Pedido pedido = pedidoService.bloquearPedidoParaConciliacao(pedidoId);
    if (metodo == null || pedido.getTemporadaPasseId() != null) return;
    if (pedido.getStatus() != Pedido.Status.PENDENTE || pedido.isRecompensa() || pedido.getPedidoOrigemId() != null)
      throw new IllegalStateException("Este pedido não está aguardando pagamento.");
    if (pedido.getDataPedido().isBefore(LocalDateTime.now().minusHours(24)))
      throw new IllegalStateException("A reserva deste pedido expirou. Faça um novo pedido.");
    var pagamento = pagamentoRepository.findByPedidoId(pedidoId).orElse(null);
    if (pagamento != null && (pagamento.getStatus() == StatusPagamento.APROVADO
        || pagamento.getStatus() == StatusPagamento.REEMBOLSADO))
      throw new IllegalStateException("Este pagamento já foi concluído.");
    boolean pix = metodo == MetodoPagamento.PIX;
    boolean mudou = formas.aplicar(pedido, pix);
    if (pagamento != null) pagamento.setMetodo(metodo);
    if (!mudou) return;
    pedidoService.registrarTrocaPagamento(pedido, pix);
    if (pagamento == null) return;
    String anterior = pagamento.getMpPreferenceId();
    pagamento.setMpPreferenceId(null);
    pagamento.setCheckoutUrl(null);
    pagamento.setValor(pedido.getTotal());
    pagamento.setStatus(StatusPagamento.PENDENTE);
    pagamentoRepository.save(pagamento);
    if (anterior != null && paymentsEnabled) encerrarLinkAnterior(anterior);
  }

  /** Se falhar, um pagamento pelo link antigo ainda cai na conciliação por divergência de valor. */
  private void encerrarLinkAnterior(String preferenceId) {
    try {
      encerrarNoProvedor(preferenceId);
    } catch (MPException | MPApiException e) {
      log.warn("Não foi possível encerrar o link de pagamento anterior.", e);
    }
  }

  protected void encerrarNoProvedor(String preferenceId) throws MPException, MPApiException {
    new PreferenceClient().update(preferenceId, PreferenceRequest.builder().expires(true)
        .expirationDateTo(java.time.OffsetDateTime.now()).build());
  }

  protected com.mercadopago.resources.payment.Payment consultarPagamento(Long id)
      throws MPException, MPApiException {
    return new com.mercadopago.client.payment.PaymentClient().get(id);
  }

  protected Preference criarNoProvedor(PreferenceRequest request)
      throws MPException, MPApiException {
    return new PreferenceClient().create(request);
  }

  /**
   * Preço de Pix não pode ser pago no cartão: a forma é escolhida de novo na tela do Mercado Pago.
   * O saldo em conta do comprador não pode ser excluído pela API.
   */
  public static List<String> tiposExcluidos(Pedido pedido) {
    return pedido.somentePix() ? List.of("ticket", "atm", "credit_card", "debit_card", "prepaid_card")
        : List.of("ticket", "atm");
  }

  public MetodoPagamento mapearMetodo(String pagamento) {
    if (pagamento == null) {
      return MetodoPagamento.PIX;
    }

    return switch (pagamento.toLowerCase()) {
      case "cartao", "credito", "cartao_credito" -> MetodoPagamento.CARTAO_CREDITO;
      case "boleto" -> throw new IllegalArgumentException("Boleto indisponível no momento. Pague com Pix ou cartão.");
      default -> MetodoPagamento.PIX;
    };
  }
}
