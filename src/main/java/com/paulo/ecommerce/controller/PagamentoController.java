package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.PagamentoService;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
@RequestMapping("/pagamento")
public class PagamentoController {

  private final com.paulo.ecommerce.service.WebhookSignature signature;
  private final PagamentoService pagamentoService;
  private final com.paulo.ecommerce.service.PedidoService pedidoService;
  private final com.paulo.ecommerce.service.ConciliacaoPagamentoService conciliacao;

  public PagamentoController(
      PagamentoService pagamentoService,
      com.paulo.ecommerce.service.PedidoService pedidoService,
      com.paulo.ecommerce.service.WebhookSignature signature,
      com.paulo.ecommerce.service.ConciliacaoPagamentoService conciliacao) {
    this.signature = signature;
    this.conciliacao = conciliacao;
    this.pedidoService = pedidoService;
    this.pagamentoService = pagamentoService;
  }

  @GetMapping("/pedido/{pedidoId}")
  public String paginaPagamento(@PathVariable Long pedidoId) {
    return "redirect:/pedidos/" + pedidoId + "?openPayment=true";
  }

  @PostMapping("/iniciar/{pedidoId}")
  public String iniciarPagamento(
      @PathVariable Long pedidoId,
      RedirectAttributes redirectAttributes,
      java.security.Principal principal) {
    pedidoService.buscarPorIdDoUsuario(pedidoId, principal.getName());
    try {
      String checkoutUrl = pagamentoService.criarPreferencia(pedidoId);
      return "redirect:" + checkoutUrl;
    } catch (Exception e) {
      redirectAttributes.addFlashAttribute("erro", "Erro ao iniciar pagamento. Tente novamente.");
      return "redirect:/pedidos/" + pedidoId + "?paymentError=true";
    }
  }

  @GetMapping("/sucesso")
  public String sucesso(@RequestParam(required = false) String preference_id) {
    Long pedidoId = null;
    if (preference_id != null) {
      // Nunca confirmar pagamento a partir de parâmetros de retorno do navegador.
      try {
        var pagamento =
            pagamentoService.buscarPorPedido(
                pagamentoService.buscarPorPreferenceId(preference_id).getPedido().getId());
        pedidoId = pagamento.getPedido().getId();
      } catch (Exception ignored) {
      }
    }
    return buildPaymentRedirect("sucesso", preference_id, pedidoId);
  }

  @GetMapping("/falha")
  public String falha(@RequestParam(required = false) String preference_id) {
    Long pedidoId = null;
    if (preference_id != null) {
      // O resultado definitivo vem da API do provedor, não deste redirecionamento.
      try {
        pedidoId = pagamentoService.buscarPorPreferenceId(preference_id).getPedido().getId();
      } catch (Exception ignored) {
      }
    }
    return buildPaymentRedirect("falha", preference_id, pedidoId);
  }

  @GetMapping("/pendente")
  public String pendente(@RequestParam(required = false) String preference_id) {
    Long pedidoId = null;
    if (preference_id != null) {
      // Apenas apresenta o retorno; não altera o estado financeiro.
      try {
        pedidoId = pagamentoService.buscarPorPreferenceId(preference_id).getPedido().getId();
      } catch (Exception ignored) {
      }
    }
    return buildPaymentRedirect("pendente", preference_id, pedidoId);
  }

  // Webhook do Mercado Pago — deve ser POST público
  @PostMapping("/webhook")
  @ResponseBody
  public ResponseEntity<Void> webhook(
      @RequestParam(required = false) String type,
      @RequestParam(name = "data.id", required = false) String dataId,
      @RequestHeader(name = "x-signature", required = false) String signed,
      @RequestHeader(name = "x-request-id", required = false) String requestId) {
    if (!signature.valid(signed, requestId, dataId)) return ResponseEntity.status(401).build();
    if (!"payment".equals(type)) return ResponseEntity.noContent().build();
    if (dataId == null || !dataId.matches("[0-9]{1,20}")) return ResponseEntity.badRequest().build();
    try {
      // Divergências (pedido encerrado, valor diferente...) são registradas para conciliação e
      // respondem 200: repetir a notificação não resolveria.
      conciliacao.processar(dataId);
      return ResponseEntity.ok().build();
    } catch (RuntimeException temporaria) {
      // Só falhas temporárias (provedor indisponível, pagamentos desligados) pedem nova tentativa.
      return ResponseEntity.status(503).build();
    }
  }

  private String buildPaymentRedirect(String status, String preferenceId, Long pedidoId) {
    var redirect =
        UriComponentsBuilder.fromPath("/pagamento/retorno").queryParam("status", status);
    Map<String, Object> valores = new HashMap<>();
    if (preferenceId != null && !preferenceId.isBlank()) {
      redirect.queryParam("preferenceId", "{preferenceId}");
      valores.put("preferenceId", preferenceId);
    }
    if (pedidoId != null) {
      redirect.queryParam("pedidoId", pedidoId);
    }
    return "redirect:" + redirect.encode().buildAndExpand(valores).toUriString();
  }
}
