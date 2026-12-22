package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EventoOpiniao;
import com.paulo.ecommerce.model.EventoSemanal;
import com.paulo.ecommerce.repository.EventoOpiniaoRepository;
import com.paulo.ecommerce.repository.EventoSemanalRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Curtidas e avaliações dos eventos (22/12/2026). Uma opinião por cliente e evento: a curtida vale a qualquer
 * momento; a nota (1 a 5) e o comentário só depois que o evento começa. A loja mostra curtidas e a média; o
 * comentário só a equipe lê. A equipe não opina (não distorce o que o público acha).
 */
@Service
public class EventoOpiniaoService {
  public static final int COMENTARIO_MAX = 500;
  private final EventoOpiniaoRepository opinioes;
  private final EventoSemanalRepository eventos;
  private final UsuarioRepository usuarios;

  public EventoOpiniaoService(EventoOpiniaoRepository opinioes, EventoSemanalRepository eventos, UsuarioRepository usuarios) {
    this.opinioes = opinioes;
    this.eventos = eventos;
    this.usuarios = usuarios;
  }

  public record Resumo(Long eventoId, long curtidas, long avaliacoes, double media, boolean curti, Integer minhaNota,
      String meuComentario) {}

  public record Item(String cliente, boolean curtiu, Integer nota, String comentario, LocalDateTime atualizadoEm) {}

  /** Resumo dos eventos que a loja lista (os 30 mais recentes), com a opinião da própria conta. */
  @Transactional(readOnly = true)
  public List<Resumo> resumo(Long usuarioId) {
    return resumo(eventos.findTop30ByOrderByInicioDesc().stream().map(e -> e.id).toList(), usuarioId);
  }

  @Transactional(readOnly = true)
  public List<Resumo> resumo(List<Long> ids, Long usuarioId) {
    if (ids.isEmpty()) return List.of();
    Map<Long, Object[]> totais = new HashMap<>();
    for (var linha : opinioes.resumo(ids)) totais.put((Long) linha[0], linha);
    Map<Long, EventoOpiniao> minhas = new HashMap<>();
    if (usuarioId != null) for (var o : opinioes.findByUsuarioIdAndEventoIdIn(usuarioId, ids)) minhas.put(o.eventoId, o);
    return ids.stream().map(id -> {
      var t = totais.get(id);
      long curtidas = t == null ? 0 : ((Number) t[1]).longValue();
      long avaliacoes = t == null ? 0 : ((Number) t[2]).longValue();
      long soma = t == null ? 0 : ((Number) t[3]).longValue();
      var minha = minhas.get(id);
      return new Resumo(id, curtidas, avaliacoes, avaliacoes == 0 ? 0 : Math.round(soma * 10.0 / avaliacoes) / 10.0,
          minha != null && minha.curtiu, minha == null || minha.nota == null ? null : minha.nota.intValue(),
          minha == null ? null : minha.comentario);
    }).toList();
  }

  @Transactional
  public void curtir(Long eventoId, String email, boolean curtir) {
    var opiniao = opiniao(eventoId, email);
    opiniao.curtiu = curtir;
    salvar(opiniao);
  }

  @Transactional
  public void avaliar(Long eventoId, String email, int nota, String comentario) {
    if (nota < 1 || nota > 5) throw new IllegalArgumentException("Escolha de 1 a 5 estrelas.");
    String texto = comentario == null ? "" : comentario.strip();
    if (texto.length() > COMENTARIO_MAX) throw new IllegalArgumentException("O comentário pode ter até 500 caracteres.");
    var evento = evento(eventoId);
    if (LocalDateTime.now().isBefore(evento.inicio)) throw new IllegalStateException("Avalie o evento depois que ele começar.");
    var opiniao = opiniao(eventoId, email);
    opiniao.nota = (short) nota;
    opiniao.comentario = texto.isEmpty() ? null : texto;
    salvar(opiniao);
  }

  /** Para o admin: as opiniões de um evento, mais recentes primeiro, com o nome do cliente. */
  @Transactional(readOnly = true)
  public List<Item> doEvento(Long eventoId) {
    return opinioes.findByEventoIdOrderByAtualizadoEmDesc(eventoId).stream().map(o -> new Item(
        usuarios.findById(o.usuarioId).map(u -> u.getNome()).orElse("Conta excluída"),
        o.curtiu, o.nota == null ? null : o.nota.intValue(), o.comentario, o.atualizadoEm)).toList();
  }

  private EventoOpiniao opiniao(Long eventoId, String email) {
    // A conta travada faz dois cliques ao mesmo tempo gravarem uma opinião só.
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    if (usuario.getRole().equipe()) throw new IllegalStateException("A equipe da loja não avalia os eventos.");
    evento(eventoId);
    return opinioes.findByEventoIdAndUsuarioId(eventoId, usuario.getId()).orElseGet(() -> {
      var nova = new EventoOpiniao();
      nova.eventoId = eventoId;
      nova.usuarioId = usuario.getId();
      nova.criadoEm = LocalDateTime.now();
      return nova;
    });
  }

  private EventoSemanal evento(Long id) {
    return eventos.findById(id).orElseThrow(() -> new IllegalArgumentException("Evento indisponível."));
  }

  private void salvar(EventoOpiniao opiniao) {
    opiniao.atualizadoEm = LocalDateTime.now();
    opinioes.save(opiniao);
  }
}
