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
  private final com.paulo.ecommerce.service.ComunidadePodioService podio;

  public ComunidadeApiController(ComunidadeService comunidade, UsuarioService usuarios,
      com.paulo.ecommerce.service.ComunidadePodioService podio) {
    this.comunidade = comunidade;
    this.usuarios = usuarios;
    this.podio = podio;
  }

  /** Pódio do grupo da conta (só para quem está num grupo do evento). */
  @GetMapping("/account/events/{id}/community/podium")
  public com.paulo.ecommerce.service.ComunidadePodioService.Podio podio(@PathVariable Long id,
      @AuthenticationPrincipal UserDetails user) {
    return podio.podio(id, user.getUsername());
  }

  /** Foto de um colega de grupo (nunca de quem está fora do grupo). */
  @GetMapping("/account/events/{id}/group-photo/{codigo}")
  public ResponseEntity<org.springframework.core.io.Resource> foto(@PathVariable Long id, @PathVariable String codigo,
      @AuthenticationPrincipal UserDetails user) {
    return AnexoController.imagem(podio.foto(id, user.getUsername(), codigo),
        org.springframework.http.CacheControl.maxAge(java.time.Duration.ofHours(1)).cachePrivate());
  }

  @GetMapping("/events/{id}/community")
  public ResponseEntity<ComunidadeService.Visao> visao(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    Long usuarioId = user == null ? null : usuarios.buscarPorEmail(user.getUsername()).getId();
    return ResponseEntity.of(comunidade.visao(id, usuarioId));
  }

  public record NovoGrupo(String nome, boolean aberto) {}
  public record CodigoGrupo(String codigo) {}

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
