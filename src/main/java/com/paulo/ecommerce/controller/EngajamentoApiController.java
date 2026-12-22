package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.model.Notificacao;
import com.paulo.ecommerce.service.EventoOpiniaoService;
import com.paulo.ecommerce.service.EventoProdutosService;
import com.paulo.ecommerce.service.EventoSemanalService;
import com.paulo.ecommerce.service.NotificacaoService;
import com.paulo.ecommerce.service.UsuarioService;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class EngajamentoApiController {
  private final UsuarioService usuarios;
  private final NotificacaoService notificacoes;
  private final EventoSemanalService eventos;
  private final EventoOpiniaoService opinioes;
  private final EventoProdutosService vitrines;

  public EngajamentoApiController(UsuarioService usuarios, NotificacaoService notificacoes,
      EventoSemanalService eventos, EventoOpiniaoService opinioes, EventoProdutosService vitrines) {
    this.usuarios = usuarios;
    this.notificacoes = notificacoes;
    this.eventos = eventos;
    this.opinioes = opinioes;
    this.vitrines = vitrines;
  }

  /** Produtos em destaque dos eventos ao vivo e dos próximos (vitrine com o multiplicador). */
  @GetMapping("/events/products")
  public List<EventoProdutosService.Vitrine> vitrines() {
    return vitrines.abertas();
  }

  /** Curtidas e média de cada evento listado, com a opinião da própria conta (sem conta, só os totais). */
  @GetMapping("/events/opinions")
  public List<EventoOpiniaoService.Resumo> opinioes(@AuthenticationPrincipal UserDetails user) {
    return opinioes.resumo(user == null ? null : usuarioId(user));
  }

  public record Curtida(boolean curtir) {}
  public record Avaliacao(int nota, String comentario) {}

  @PostMapping("/account/events/{id}/like")
  public void curtir(@PathVariable Long id, @RequestBody Curtida pedido, @AuthenticationPrincipal UserDetails user) {
    opinioes.curtir(id, user.getUsername(), pedido.curtir());
  }

  @PostMapping("/account/events/{id}/review")
  public void avaliar(@PathVariable Long id, @RequestBody Avaliacao pedido, @AuthenticationPrincipal UserDetails user) {
    opinioes.avaliar(id, user.getUsername(), pedido.nota(), pedido.comentario());
  }

  /** Comentários públicos de um evento ("relevantes" ou "recentes"). */
  @GetMapping("/events/{id}/comments")
  public List<EventoOpiniaoService.Comentario> comentarios(@PathVariable Long id,
      @RequestParam(defaultValue = "relevantes") String ordem, @AuthenticationPrincipal UserDetails user) {
    return opinioes.comentarios(id, user == null ? null : usuarioId(user), ordem);
  }

  @PostMapping("/account/events/comments/{opiniaoId}/like")
  public void curtirComentario(@PathVariable Long opiniaoId, @RequestBody Curtida pedido, @AuthenticationPrincipal UserDetails user) {
    opinioes.curtirComentario(opiniaoId, user.getUsername(), pedido.curtir());
  }

  @GetMapping("/events")
  public List<EventoSemanalService.Visao> eventos(@AuthenticationPrincipal UserDetails user) {
    return eventos.listar(user == null ? null : usuarioId(user));
  }

  @PostMapping("/account/events/{id}/claim")
  public void resgatar(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    eventos.resgatar(id, user.getUsername());
  }

  @GetMapping("/account/events/badges")
  public List<String> selos(@AuthenticationPrincipal UserDetails user) {
    return eventos.selos(usuarioId(user));
  }

  @GetMapping("/account/notifications")
  public NotificacaoService.Caixa notificacoes(@AuthenticationPrincipal UserDetails user) {
    return notificacoes.caixa(usuarioId(user));
  }

  @PostMapping("/account/notifications/read/{id}")
  public void marcarLidas(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    notificacoes.marcarLidas(usuarioId(user), id);
  }

  @GetMapping("/account/notifications/inbox")
  public NotificacaoService.Correio correio(@RequestParam(required = false) Notificacao.Tipo tipo,
      @RequestParam(required = false) Long antes, @RequestParam(defaultValue = "false") boolean naoLidas,
      @AuthenticationPrincipal UserDetails user) {
    return notificacoes.correio(usuarioId(user), tipo, antes, naoLidas);
  }

  public record Selecao(List<Long> ids, Boolean lida) {}
  public record Resultado(int alteradas) {}

  /** Lixeira do sino: tira do sino, a mensagem continua no Correio. */
  @PostMapping("/account/notifications/hide")
  public Resultado tirarDoSino(@RequestBody Selecao selecao, @AuthenticationPrincipal UserDetails user) {
    return new Resultado(notificacoes.ocultarDoSino(usuarioId(user), selecao.ids()));
  }

  @PostMapping("/account/notifications/mark")
  public Resultado marcar(@RequestBody Selecao selecao, @AuthenticationPrincipal UserDetails user) {
    return new Resultado(notificacoes.marcar(usuarioId(user), selecao.ids(), !Boolean.FALSE.equals(selecao.lida())));
  }

  /** Excluir de vez, pela página do Correio. */
  @PostMapping("/account/notifications/delete")
  public Resultado excluir(@RequestBody Selecao selecao, @AuthenticationPrincipal UserDetails user) {
    return new Resultado(notificacoes.excluir(usuarioId(user), selecao.ids()));
  }

  @PostMapping("/account/notifications/{id}/open")
  public NotificacaoService.Item abrir(@PathVariable Long id, @AuthenticationPrincipal UserDetails user) {
    return notificacoes.abrir(usuarioId(user), id);
  }

  private Long usuarioId(UserDetails user) {
    return usuarios.buscarPorEmail(user.getUsername()).getId();
  }
}
