package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.EventoOpiniao;
import com.paulo.ecommerce.model.EventoOpiniaoCurtida;
import com.paulo.ecommerce.repository.EventoOpiniaoCurtidaRepository;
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
 * momento; a nota (1 a 5) e o comentário só depois que o evento começa. Desde 22/12/2026 os comentários são
 * públicos: qualquer pessoa lê, os mais relevantes primeiro (mais curtidas, depois os mais recentes); clientes
 * curtem os comentários dos outros, sem responder. Palavrão é recusado e o admin pode ocultar um comentário.
 * A equipe não opina (não distorce o que o público acha).
 */
@Service
public class EventoOpiniaoService {
  public static final int COMENTARIO_MAX = 500;
  private final EventoOpiniaoRepository opinioes;
  private final EventoSemanalRepository eventos;
  private final UsuarioRepository usuarios;
  private final EventoOpiniaoCurtidaRepository curtidas;
  private final NotificacaoService notificacoes;

  public EventoOpiniaoService(EventoOpiniaoRepository opinioes, EventoSemanalRepository eventos, UsuarioRepository usuarios,
      EventoOpiniaoCurtidaRepository curtidas, NotificacaoService notificacoes) {
    this.opinioes = opinioes;
    this.eventos = eventos;
    this.usuarios = usuarios;
    this.curtidas = curtidas;
    this.notificacoes = notificacoes;
  }

  public record Resumo(Long eventoId, long curtidas, long avaliacoes, double media, boolean curti, Integer minhaNota,
      String meuComentario, long comentarios) {}

  public record Item(Long id, String cliente, boolean curtiu, Integer nota, String comentario, boolean oculta,
      long curtidasComentario, LocalDateTime atualizadoEm) {}

  /** Comentário público: nome de exibição do autor (nunca o e-mail), a nota, o texto e as curtidas. */
  public record Comentario(Long id, String autor, Integer nota, String texto, long curtidas, boolean curti, boolean meu,
      LocalDateTime quando) {}

  public static final int COMENTARIOS_MAX = 100;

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
    Map<Long, Long> comentarios = new HashMap<>();
    for (var linha : opinioes.comentarios(ids)) comentarios.put((Long) linha[0], ((Number) linha[1]).longValue());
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
          minha == null ? null : minha.comentario, comentarios.getOrDefault(id, 0L));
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
    if (NomeExibicao.comentarioImproprio(texto))
      throw new IllegalArgumentException("O comentário tem palavras que não podem ser publicadas. Reescreva sem palavrões ou ofensas.");
    var evento = evento(eventoId);
    if (LocalDateTime.now().isBefore(evento.inicio)) throw new IllegalStateException("Avalie o evento depois que ele começar.");
    var opiniao = opiniao(eventoId, email);
    opiniao.nota = (short) nota;
    String novo = texto.isEmpty() ? null : texto;
    if (!java.util.Objects.equals(novo, opiniao.comentario)) opiniao.oculta = false; // texto novo volta a aparecer
    opiniao.comentario = novo;
    salvar(opiniao);
  }

  /** Para o admin: as opiniões de um evento, mais recentes primeiro, com o nome do cliente. */
  @Transactional(readOnly = true)
  public List<Item> doEvento(Long eventoId) {
    var lista = opinioes.findByEventoIdOrderByAtualizadoEmDesc(eventoId);
    var contagem = contagem(lista.stream().map(o -> o.id).toList());
    return lista.stream().map(o -> new Item(o.id,
        usuarios.findById(o.usuarioId).map(u -> u.getNome()).orElse("Conta excluída"),
        o.curtiu, o.nota == null ? null : o.nota.intValue(), o.comentario, o.oculta, contagem.getOrDefault(o.id, 0L),
        o.atualizadoEm)).toList();
  }

  /** Comentários visíveis de um evento: "relevantes" (mais curtidas, depois os mais recentes) ou "recentes". */
  @Transactional(readOnly = true)
  public List<Comentario> comentarios(Long eventoId, Long usuarioId, String ordem) {
    evento(eventoId);
    var lista = opinioes.findByEventoIdAndComentarioIsNotNullAndOcultaFalse(eventoId);
    var ids = lista.stream().map(o -> o.id).toList();
    var contagem = contagem(ids);
    var minhas = usuarioId == null || ids.isEmpty() ? java.util.Set.<Long>of()
        : curtidas.findByUsuarioIdAndOpiniaoIdIn(usuarioId, ids).stream().map(c -> c.opiniaoId)
            .collect(java.util.stream.Collectors.toSet());
    var autores = new HashMap<Long, String>();
    for (var u : usuarios.findAllById(lista.stream().map(o -> o.usuarioId).distinct().toList()))
      autores.put(u.getId(), NomeExibicao.publico(u.getNomeExibicao(), u.getNome()));
    java.util.Comparator<EventoOpiniao> recentes = java.util.Comparator.comparing((EventoOpiniao o) -> o.atualizadoEm).reversed();
    var ordenacao = "recentes".equals(ordem) ? recentes
        : java.util.Comparator.comparing((EventoOpiniao o) -> contagem.getOrDefault(o.id, 0L)).reversed().thenComparing(recentes);
    return lista.stream().sorted(ordenacao).limit(COMENTARIOS_MAX).map(o -> new Comentario(o.id,
        autores.getOrDefault(o.usuarioId, "Jogador"), o.nota == null ? null : o.nota.intValue(), o.comentario,
        contagem.getOrDefault(o.id, 0L), minhas.contains(o.id), o.usuarioId.equals(usuarioId), o.atualizadoEm)).toList();
  }

  /** Curtir (ou tirar a curtida de) o comentário de outro cliente. Não há respostas: cada um só escreve o seu. */
  @Transactional
  public void curtirComentario(Long opiniaoId, String email, boolean curtir) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    if (usuario.getRole().equipe()) throw new IllegalStateException("A equipe da loja não curte comentários.");
    var opiniao = opinioes.findById(opiniaoId).filter(o -> o.comentario != null && !o.oculta)
        .orElseThrow(() -> new IllegalArgumentException("Comentário indisponível."));
    if (opiniao.usuarioId.equals(usuario.getId())) throw new IllegalStateException("Você não pode curtir o próprio comentário.");
    var chave = new EventoOpiniaoCurtida.Chave(opiniaoId, usuario.getId());
    if (!curtir) { curtidas.deleteById(chave); return; }
    if (curtidas.existsById(chave)) return;
    var curtida = new EventoOpiniaoCurtida();
    curtida.opiniaoId = opiniaoId;
    curtida.usuarioId = usuario.getId();
    curtida.criadoEm = LocalDateTime.now();
    curtidas.save(curtida);
  }

  /** Admin: oculta ou mostra de novo um comentário. Ocultado, o autor é avisado no Correio (sem o motivo interno). */
  @Transactional
  public void ocultar(Long opiniaoId, boolean ocultar) {
    var opiniao = opinioes.findById(opiniaoId).orElseThrow(() -> new IllegalArgumentException("Opinião indisponível."));
    if (opiniao.oculta == ocultar) return;
    opiniao.oculta = ocultar;
    opinioes.save(opiniao);
    if (ocultar) notificacoes.registrar(opiniao.usuarioId, "Comentário ocultado",
        "Seu comentário sobre o evento " + evento(opiniao.eventoId).titulo + " foi retirado da página por não seguir as regras.", "/eventos");
  }

  private Map<Long, Long> contagem(List<Long> ids) {
    Map<Long, Long> mapa = new HashMap<>();
    if (ids.isEmpty()) return mapa;
    for (var linha : curtidas.contagem(ids)) mapa.put((Long) linha[0], ((Number) linha[1]).longValue());
    return mapa;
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
