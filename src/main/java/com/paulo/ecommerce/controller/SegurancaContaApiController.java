package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.AcessoContaService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Meu perfil → Segurança (etapa D1): aparelhos conectados, encerrar sessões e atividade recente. Sempre da própria conta. */
@RestController
@RequestMapping("/api/account/security")
public class SegurancaContaApiController {
  private final AcessoContaService acessos;
  private final com.paulo.ecommerce.service.EmailTrocaService trocaEmail;

  public SegurancaContaApiController(AcessoContaService acessos, com.paulo.ecommerce.service.EmailTrocaService trocaEmail) {
    this.acessos = acessos;
    this.trocaEmail = trocaEmail;
  }

  @GetMapping
  public AcessoContaService.Painel painel(@AuthenticationPrincipal UserDetails conta, HttpServletRequest http) {
    return acessos.painel(conta.getUsername(), sessaoAtual(http));
  }

  @PostMapping("/sessions/{id}/end")
  public AcessoContaService.Painel encerrar(@PathVariable String id, @AuthenticationPrincipal UserDetails conta, HttpServletRequest http) {
    if (!id.matches("[0-9a-f]{16}")) throw new IllegalArgumentException("Sessão inválida.");
    acessos.encerrar(conta.getUsername(), sessaoAtual(http), id, http);
    return acessos.painel(conta.getUsername(), sessaoAtual(http));
  }

  @PostMapping("/sessions/end-others")
  public Map<String, Integer> encerrarOutras(@AuthenticationPrincipal UserDetails conta, HttpServletRequest http) {
    return Map.of("encerradas", acessos.encerrarOutras(conta.getUsername(), sessaoAtual(http), http));
  }

  public record TrocaEmail(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 160) String novoEmail,
      @jakarta.validation.constraints.Size(max = 72) String senhaAtual) {}

  /** Pede a troca de e-mail (etapa D2): o link vai para o endereço novo; só lá a troca acontece. */
  @PostMapping("/email-change")
  @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
  public void trocarEmail(@jakarta.validation.Valid @RequestBody TrocaEmail pedido, @AuthenticationPrincipal UserDetails conta) {
    trocaEmail.pedir(conta.getUsername(), pedido.novoEmail(), pedido.senhaAtual());
  }

  private static String sessaoAtual(HttpServletRequest http) {
    var sessao = http.getSession(false);
    return sessao == null ? null : sessao.getId();
  }
}
