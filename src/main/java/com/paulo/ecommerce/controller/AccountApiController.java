package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.api.AccountOrderDetailResponse;
import com.paulo.ecommerce.dto.api.AccountOrderItemResponse;
import com.paulo.ecommerce.dto.api.AccountOrderSummaryResponse;
import com.paulo.ecommerce.dto.api.AccountProfileResponse;
import com.paulo.ecommerce.dto.api.PaymentRedirectRequest;
import com.paulo.ecommerce.dto.api.PaymentRedirectResponse;
import com.paulo.ecommerce.dto.api.UpdateProfileRequest;
import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.service.PagamentoService;
import com.paulo.ecommerce.service.PedidoService;
import com.paulo.ecommerce.service.UsuarioService;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/account")
public class AccountApiController {
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.ProdutoService catalogo;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.CadastroTitular titular;

  private static final DateTimeFormatter DATE_TIME_FORMATTER =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  private final UsuarioService usuarioService;
  private final PedidoService pedidoService;
  private final PagamentoService pagamentoService;

  public AccountApiController(
      UsuarioService usuarioService,
      PedidoService pedidoService,
      PagamentoService pagamentoService) {
    this.usuarioService = usuarioService;
    this.pedidoService = pedidoService;
    this.pagamentoService = pagamentoService;
  }

  @GetMapping("/profile")
  public AccountProfileResponse profile(@AuthenticationPrincipal UserDetails userDetails) {
    Usuario usuario = usuarioService.buscarPorEmail(userDetails.getUsername());
    int totalPedidos = pedidoService.listarPorUsuario(usuario.getEmail()).size();
    return new AccountProfileResponse(
        usuario.getId(),
        usuario.getNome(),
        usuario.getEmail(),
        usuario.getRole().name(),
        totalPedidos,
        com.paulo.ecommerce.service.Cpf.mascarar(usuario.getCpf()),
        titular.completo(usuario));
  }

  public record CompletarCadastroRequest(String cpf, boolean maioridade, boolean aceiteTermos) {}

  /** Contas antigas, criadas antes da exigência de CPF, completam o cadastro para comprar. */
  @PutMapping("/cadastro")
  public AccountProfileResponse completarCadastro(
      @RequestBody CompletarCadastroRequest request, @AuthenticationPrincipal UserDetails userDetails) {
    usuarioService.completarCadastro(
        userDetails.getUsername(), request.cpf(), request.maioridade(), request.aceiteTermos());
    return profile(userDetails);
  }

  @PutMapping("/profile")
  public AccountProfileResponse updateProfile(
      @RequestBody UpdateProfileRequest request,
      @AuthenticationPrincipal UserDetails userDetails,
      jakarta.servlet.http.HttpServletRequest http) {
    Usuario usuario = usuarioService.buscarPorEmail(userDetails.getUsername());
    var sessao = http.getSession(false);
    Usuario atualizado =
        usuarioService.atualizarPerfil(
            usuario.getId(),
            request.nome(),
            request.senha(),
            request.senhaAtual(),
            sessao == null ? null : sessao.getId());
    int totalPedidos = pedidoService.listarPorUsuario(atualizado.getEmail()).size();
    return new AccountProfileResponse(
        atualizado.getId(),
        atualizado.getNome(),
        atualizado.getEmail(),
        atualizado.getRole().name(),
        totalPedidos,
        com.paulo.ecommerce.service.Cpf.mascarar(atualizado.getCpf()),
        titular.completo(atualizado));
  }

  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.ConfirmacaoEmailService confirmacaoEmail;

  @PostMapping("/email/resend")
  @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
  public void reenviarConfirmacao(@AuthenticationPrincipal UserDetails userDetails) {
    confirmacaoEmail.reenviar(userDetails.getUsername());
  }

  @GetMapping("/orders")
  public List<AccountOrderSummaryResponse> orders(
      @AuthenticationPrincipal UserDetails userDetails) {
    return pedidoService.listarPorUsuario(userDetails.getUsername()).stream()
        .map(this::toSummary)
        .toList();
  }

  @GetMapping("/orders/{id}")
  public AccountOrderDetailResponse orderDetail(
      @PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
    Pedido pedido = pedidoService.buscarPorIdDoUsuario(id, userDetails.getUsername());
    return toDetail(pedido);
  }

  @PostMapping("/orders/{id}/cancel")
  public AccountOrderDetailResponse cancelOrder(
      @PathVariable Long id, @AuthenticationPrincipal UserDetails userDetails) {
    pedidoService.cancelarPedido(id, userDetails.getUsername());
    Pedido pedido = pedidoService.buscarPorIdDoUsuario(id, userDetails.getUsername());
    return toDetail(pedido);
  }

  @PostMapping("/orders/{id}/payment")
  public PaymentRedirectResponse payment(
      @PathVariable Long id,
      @RequestBody(required = false) PaymentRedirectRequest request,
      @AuthenticationPrincipal UserDetails userDetails) {
    Pedido pedido = pedidoService.buscarPorIdDoUsuario(id, userDetails.getUsername());
    String pagamentoSelecionado = request == null ? null : request.pagamento();
    Pagamento.MetodoPagamento metodo = pagamentoService.mapearMetodo(pagamentoSelecionado);
    String redirectUrl = pagamentoService.iniciarFluxoPagamento(pedido.getId(), metodo);
    return new PaymentRedirectResponse(redirectUrl);
  }

  private AccountOrderSummaryResponse toSummary(Pedido pedido) {
    return new AccountOrderSummaryResponse(
        pedido.getId(),
        pedido.getNumero(),
        pedido.getStatus().name(),
        pedido.getTotal(),
        pedido.getSubtotal(),
        pedido.getFrete(),
        pedido.getDataPedido().format(DATE_TIME_FORMATTER),
        pedido.getItens() == null
            ? 0
            : pedido.getItens().stream().mapToInt(item -> item.getQuantidade()).sum(),
        resolvePaymentStatus(pedido),
        toItems(pedido));
  }

  private AccountOrderDetailResponse toDetail(Pedido pedido) {
    Pagamento pagamento = findPagamento(pedido);
    return new AccountOrderDetailResponse(
        pedido.getId(),
        pedido.getNumero(),
        pedido.getStatus().name(),
        pedido.getTotal(),
        pedido.getSubtotal(),
        pedido.getFrete(),
        pedido.getDesconto() == null ? BigDecimal.ZERO : pedido.getDesconto(),
        pedido.getDataPedido().format(DATE_TIME_FORMATTER),
        pedido.getEnderecoEntrega(),
        pedido.getNomeDestinatario(),
        pedido.getTelefoneContato(),
        pedido.getCepEntrega(),
        pedido.getCidadeEntrega(),
        pedido.getEstadoEntrega(),
        pedido.getComplementoEntrega(),
        pedido.getObservacoes(),
        resolvePaymentStatus(pedido),
        pagamento == null || pagamento.getMetodo() == null ? null : pagamento.getMetodo().name(),
        pagamento == null || pagamento.getPagoEm() == null
            ? null
            : pagamento.getPagoEm().format(DATE_TIME_FORMATTER),
        toItems(pedido),
        com.paulo.ecommerce.service.FreteService.previsao(pedido.getPrazoEntregaMin(), pedido.getPrazoEntregaMax(),
            com.paulo.ecommerce.service.FreteService.inicioContagem(pedido)));
  }

  private List<AccountOrderItemResponse> toItems(Pedido pedido) {
    if (pedido.getItens() == null) return List.of();
    return pedido.getItens().stream().map(item -> {
      var produto = item.getProduto();
      return new AccountOrderItemResponse(produto.getId(), item.getNomeSnapshot(), item.getImagemSnapshot(),
          item.getQuantidade(), item.getPrecoUnitario(),
          item.getPrecoUnitario().multiply(BigDecimal.valueOf(item.getQuantidade())),
          produto.getDescricaoCurta(), catalogo.disponivelNaLoja(produto) && pedido.getTemporadaPasseId() == null,
          pedido.getTemporadaPasseId() == null ? item.getTipo().name() : "PASSE");
    }).toList();
  }

  private String resolvePaymentStatus(Pedido pedido) {
    if (pedido.getPedidoOrigemId()!=null) return "TROCA_ISENTA";
    if (pedido.isRecompensa()) return "ISENTO";
    Pagamento pagamento = findPagamento(pedido);
    return pagamento == null ? "SEM_PAGAMENTO" : pagamento.getStatus().name();
  }

  private Pagamento findPagamento(Pedido pedido) {
    try {
      return pagamentoService.buscarPorPedido(pedido.getId());
    } catch (RuntimeException ignored) {
      return null;
    }
  }
}
