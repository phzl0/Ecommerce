package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.dto.api.PasseAcaoRequest;
import com.paulo.ecommerce.dto.api.PasseClaimResponse;
import com.paulo.ecommerce.dto.api.PasseDashboardResponse;
import com.paulo.ecommerce.dto.api.PasseMissaoResponse;
import com.paulo.ecommerce.dto.api.PasseNivelResponse;
import java.util.List;
import com.paulo.ecommerce.model.PasseAcaoTipo;
import com.paulo.ecommerce.service.PasseService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pass")
public class PasseApiController {

  @org.springframework.beans.factory.annotation.Autowired
  private com.paulo.ecommerce.service.PagamentoService pagamentos;

  private final PasseService passeService;
  @org.springframework.beans.factory.annotation.Autowired
  private com.paulo.ecommerce.service.MissoesContaService missoesConta;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.PasseResumoService resumo;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.TutorialPasseService tutorialPasse;
  @org.springframework.beans.factory.annotation.Autowired private com.paulo.ecommerce.service.VendaPremium vendaPremium;

  public PasseApiController(PasseService passeService) {
    this.passeService = passeService;
  }

  @GetMapping("/missions/product/{produtoId}")
  public java.util.List<com.paulo.ecommerce.dto.api.PasseMissaoResponse> missoesProduto(@PathVariable Long produtoId,@AuthenticationPrincipal UserDetails userDetails){return passeService.missoesDoProduto(userDetails.getUsername(),produtoId);}

  @GetMapping("/preview")
  public List<PasseNivelResponse> preview() {
    return passeService.visualizarTrilha();
  }

  @GetMapping("/missions/preview")
  public Object missionsPreview() { return passeService.visualizarMissoes(); }

  /** Barra de nível do cabeçalho: leve, sem check-in. */
  @GetMapping("/resumo")
  public com.paulo.ecommerce.service.PasseResumoService.Resumo resumo(@AuthenticationPrincipal UserDetails userDetails) {
    return resumo.resumo(userDetails.getUsername());
  }

  @GetMapping("/history")
  public com.paulo.ecommerce.dto.api.PasseHistoricoPeriodoResponse historico(@AuthenticationPrincipal UserDetails user,
      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate de,
      @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate ate,
      @RequestParam(required = false) Integer dias) {
    return passeService.historicoXp(user.getUsername(), de, ate, dias);
  }

  @GetMapping("/current")
  public PasseDashboardResponse current(@AuthenticationPrincipal UserDetails userDetails) {
    // Quem já tinha confirmado o e-mail ou completado o perfil ganha a missão ao abrir o passe.
    try {
      missoesConta.verificarConta(userDetails.getUsername());
    } catch (RuntimeException falha) {
      // O passe abre mesmo se a conferência falhar; ela é repetida na próxima abertura.
    }
    return passeService.carregarDashboard(userDetails.getUsername());
  }

  public record TutorialRequest(boolean concluido, int passo) {}

  /** Encerra o tutorial do passe (concluído ou pulado) e credita o bônus uma única vez. */
  @PostMapping("/tutorial")
  public com.paulo.ecommerce.service.TutorialPasseService.Resultado tutorial(
      @RequestBody TutorialRequest pedido, @AuthenticationPrincipal UserDetails userDetails) {
    return tutorialPasse.encerrar(userDetails.getUsername(), pedido.concluido(), pedido.passo());
  }

  @GetMapping("/missions/review/{produtoId}")
  public List<PasseMissaoResponse> reviewMissions(
      @PathVariable Long produtoId, @AuthenticationPrincipal UserDetails user) {
    return passeService.missoesDeAvaliacao(user.getUsername(), produtoId);
  }

  @PostMapping("/rewards/{id}/apply")
  public void apply(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    passeService.aplicarTema(user.getUsername(), id);
  }

  @GetMapping("/rewards")
  public java.util.List<java.util.Map<String, Object>> rewards(
      @AuthenticationPrincipal UserDetails user) {
    return passeService.colecao(user.getUsername());
  }

  @GetMapping("/rewards/{id}/download")
  public org.springframework.http.ResponseEntity<byte[]> download(
      @PathVariable Long id,
      @org.springframework.web.bind.annotation.RequestParam(defaultValue = "false") boolean inline,
      @AuthenticationPrincipal UserDetails user) {
    return org.springframework.http.ResponseEntity.ok()
        .header(
            "Content-Disposition",
            (inline ? "inline" : "attachment") + "; filename=level-beneficio-" + id + ".svg")
        .contentType(org.springframework.http.MediaType.valueOf("image/svg+xml"))
        .body(passeService.baixarBeneficio(user.getUsername(), id));
  }

  @PostMapping("/premium")
  public com.paulo.ecommerce.dto.api.PaymentRedirectResponse premium(
      @AuthenticationPrincipal UserDetails user) {
    if (!vendaPremium.aberta())
      throw new IllegalStateException("A compra do Passe Premium não está disponível agora.");
    Long id = passeService.criarPedidoPremium(user.getUsername());
    return new com.paulo.ecommerce.dto.api.PaymentRedirectResponse(
        pagamentos.iniciarFluxoPagamento(
            id, com.paulo.ecommerce.model.Pagamento.MetodoPagamento.PIX));
  }

  @PostMapping("/actions")
  public void action(
      @RequestBody PasseAcaoRequest request, @AuthenticationPrincipal UserDetails userDetails) {
    PasseAcaoTipo acaoTipo = PasseAcaoTipo.valueOf(request.acao());
    if (acaoTipo != PasseAcaoTipo.CHECKIN
        && acaoTipo != PasseAcaoTipo.VIEW_PRODUCT
        && acaoTipo != PasseAcaoTipo.ADD_TO_CART) {
      throw new IllegalArgumentException("Esta ação só pode ser confirmada pelo servidor.");
    }
    if (request.valor() != null && request.valor() != 1)
      throw new IllegalArgumentException("A quantidade desta ação deve ser 1.");
    int valor = 1;
    passeService.registrarAcaoNavegador(userDetails.getUsername(), acaoTipo, request.referencia());
  }

  @PostMapping("/rewards/{rewardId}/claim")
  public PasseClaimResponse claimReward(
      @PathVariable Long rewardId, @RequestBody(required = false) java.util.Map<String, Long> escolha,
      @AuthenticationPrincipal UserDetails userDetails) {
    return passeService.reclamarRecompensa(userDetails.getUsername(), rewardId,
        escolha == null ? null : escolha.get("produtoId"));
  }
}
