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

  public SegurancaContaApiController(AcessoContaService acessos) {
    this.acessos = acessos;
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

  private static String sessaoAtual(HttpServletRequest http) {
    var sessao = http.getSession(false);
    return sessao == null ? null : sessao.getId();
  }
}
