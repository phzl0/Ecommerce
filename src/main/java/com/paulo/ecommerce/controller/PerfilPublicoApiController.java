package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.PerfilPublicoService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Perfil público: leitura aberta pelo código e edição pelo próprio cliente. */
@RestController
public class PerfilPublicoApiController {
  private final PerfilPublicoService perfis;

  public PerfilPublicoApiController(PerfilPublicoService perfis) {
    this.perfis = perfis;
  }

  /** Perfil escondido, inexistente ou de conta bloqueada dá a mesma resposta: 404. */
  @GetMapping("/api/store/jogadores/{codigo}")
  public ResponseEntity<PerfilPublicoService.Jogador> jogador(@PathVariable String codigo) {
    return perfis.jogador(codigo)
        .map(j -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(j))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  @GetMapping("/api/account/perfil-publico")
  public PerfilPublicoService.Meu meu(@AuthenticationPrincipal UserDetails user) {
    return perfis.meu(user.getUsername());
  }

  @PutMapping("/api/account/perfil-publico")
  public PerfilPublicoService.Meu salvar(@AuthenticationPrincipal UserDetails user,
      @RequestBody PerfilPublicoService.Alteracao alteracao) {
    return perfis.salvar(user.getUsername(), alteracao);
  }
}
