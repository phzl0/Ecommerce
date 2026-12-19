package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.CheckoutForm;
import com.paulo.ecommerce.dto.api.CheckoutRequest;
import com.paulo.ecommerce.dto.api.CheckoutItemRequest;
import com.paulo.ecommerce.dto.api.CheckoutResponse;
import com.paulo.ecommerce.exception.CamposInvalidosException;
import com.paulo.ecommerce.model.Pagamento;
import com.paulo.ecommerce.service.EnderecoCompraService;
import com.paulo.ecommerce.service.PagamentoService;
import com.paulo.ecommerce.service.PedidoService;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkout")
public class CheckoutApiController {

  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(CheckoutApiController.class);

  private final PedidoService pedidoService;
  private final PagamentoService pagamentoService;

  private final EnderecoCompraService enderecos;
  private final Validator validator;

  public CheckoutApiController(PedidoService pedidoService, PagamentoService pagamentoService,
      EnderecoCompraService enderecos, Validator validator) {
    this.pedidoService = pedidoService;
    this.pagamentoService = pagamentoService;
    this.enderecos = enderecos;
    this.validator = validator;
  }

  @org.springframework.web.bind.annotation.GetMapping("/config")
  public java.util.Map<String, Boolean> config() {
    return pagamentoService.configuracaoPublica();
  }

  public record CotacaoRequest(
      @NotEmpty @Size(max = 100) List<@NotNull @Valid CheckoutItemRequest> itens,
      @Size(max = 60) String cupom,
      @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z]{2}") String uf,
      @Size(max = 20) String pagamento) {}

  @PostMapping("/quote")
  public PedidoService.Cotacao cotar(
      @Valid @RequestBody CotacaoRequest request, @AuthenticationPrincipal UserDetails user) {
    return pedidoService.cotar(user == null ? null : user.getUsername(), request.cupom(), request.itens(), request.uf(),
        request.pagamento() != null && pagamentoService.mapearMetodo(request.pagamento()) == Pagamento.MetodoPagamento.PIX);
  }

  @PostMapping("/orders")
  public CheckoutResponse criarPedido(
      @Valid @RequestBody CheckoutRequest request,
      @AuthenticationPrincipal UserDetails userDetails) {
    // Antes de criar o pedido: define o preço e recusa formas indisponíveis.
    Pagamento.MetodoPagamento metodo = pagamentoService.mapearMetodo(request.getPagamento());
    boolean entrega = pedidoService.precisaEntrega(request.getItens());
    if (entrega) exigirEndereco(request);
    CheckoutForm form = new CheckoutForm();
    form.setPix(metodo == Pagamento.MetodoPagamento.PIX);
    form.setCupom(request.getCupom());
    form.setNomeDestinatario(request.getNome());
    form.setTelefoneContato(request.getTelefone());
    form.setCep(request.getCep());
    form.setLogradouro(request.getEndereco());
    form.setNumero(request.getNumero());
    form.setComplemento(request.getComplemento());
    form.setBairro(request.getBairro());
    form.setCidade(request.getCidade());
    form.setUf(request.getEstado());
    form.setObservacoes("Pagamento selecionado: " + request.getPagamento());

    var pedido =
        pedidoService.finalizarPedidoApi(
            userDetails.getUsername(), form, request.getItens(), request.getIdempotencyKey());

    if (entrega && request.isSalvarEndereco()) {
      try {
        enderecos.guardar(userDetails.getUsername(), request);
      } catch (RuntimeException error) {
        // Conveniência: nunca pode derrubar um pedido já criado.
        log.warn("Endereço do pedido {} não foi salvo na conta: {}", pedido.getId(), error.getClass().getSimpleName());
      }
    }

    String redirectUrl;
    try {
      redirectUrl = pagamentoService.iniciarFluxoPagamento(pedido.getId(), metodo);
    } catch (RuntimeException error) {
      redirectUrl = "/pedidos/" + pedido.getId() + "?paymentError=true";
    }
    return new CheckoutResponse(pedido.getId(), pedido.getNumero(), redirectUrl);
  }

  private void exigirEndereco(CheckoutRequest request) {
    var campos = new java.util.LinkedHashMap<String, String>();
    for (var erro : validator.validate(request, CheckoutRequest.Entrega.class))
      campos.put(erro.getPropertyPath().toString(), erro.getMessage());
    if (!campos.isEmpty()) throw new CamposInvalidosException(campos);
  }
}
