package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.service.ComunidadeService;
import com.paulo.ecommerce.service.UsuarioService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

/** Missão da Comunidade: painel público do evento e as ações da conta (participar e grupos). */
@RestController
@RequestMapping("/api")
public class ComunidadeApiController {
  private final ComunidadeService comunidade;
  private final UsuarioService usuarios;

  public ComunidadeApiController(ComunidadeService comunidade, UsuarioService usuarios) {
    this.comunidade = comunidade;
    this.usuarios = usuarios;
  }

  @GetMapping("/events/{id}/community")
  public ResponseEntity<ComunidadeService.Visao> visao(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    Long usuarioId = user == null ? null : usuarios.buscarPorEmail(user.getUsername()).getId();
    return ResponseEntity.of(comunidade.visao(id, usuarioId));
  }

  public record NovoGrupo(String nome, boolean aberto) {}
  public record CodigoGrupo(String codigo) {}

  @PostMapping("/account/events/{id}/community/join")
  public void participar(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    comunidade.participar(id, user.getUsername());
  }

  @PostMapping("/account/events/{id}/community/groups")
  public ComunidadeService.Grupo criarGrupo(@PathVariable Long id, @RequestBody NovoGrupo pedido,
      @AuthenticationPrincipal UserDetails user) {
    return comunidade.criarGrupo(id, user.getUsername(), pedido.nome(), pedido.aberto());
  }

  @PostMapping("/account/events/{id}/community/groups/join")
  public ComunidadeService.Grupo entrarGrupo(@PathVariable Long id, @RequestBody CodigoGrupo pedido,
      @AuthenticationPrincipal UserDetails user) {
    return comunidade.entrarGrupo(id, user.getUsername(), pedido.codigo());
  }

  @PostMapping("/account/events/{id}/community/groups/leave")
  public void sairGrupo(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    comunidade.sairGrupo(id, user.getUsername());
  }
}
