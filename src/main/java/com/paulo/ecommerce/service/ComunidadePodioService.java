package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pódio do grupo na Missão da Comunidade (etapa 4 de 22/12/2026): os membros do grupo (até 6) por quem mais
 * rendeu XP do evento, com as compras de cada um. É só reconhecimento: a posição não dá prêmio (regra do
 * ranking, seção 8 do CLAUDE.md). A foto de perfil aparece só para quem está no mesmo grupo; o resto da loja
 * nunca a vê. A equipe pode remover uma foto imprópria (Admin → cliente → Ver como cliente).
 */
@Service
public class ComunidadePodioService {
  private final EventoSemanalRepository eventos;
  private final EventoGrupoRepository grupos;
  private final EventoParticipanteRepository participantes;
  private final UsuarioRepository usuarios;
  private final PedidoRepository pedidos;
  private final EventoSemanalService eventosSemanais;
  private final ComunidadeService comunidade;
  private final FotoPerfilService fotos;

  public ComunidadePodioService(EventoSemanalRepository eventos, EventoGrupoRepository grupos,
      EventoParticipanteRepository participantes, UsuarioRepository usuarios, PedidoRepository pedidos,
      EventoSemanalService eventosSemanais, ComunidadeService comunidade, FotoPerfilService fotos) {
    this.eventos = eventos;
    this.grupos = grupos;
    this.participantes = participantes;
    this.usuarios = usuarios;
    this.pedidos = pedidos;
    this.eventosSemanais = eventosSemanais;
    this.comunidade = comunidade;
    this.fotos = fotos;
  }

  public record Jogador(int posicao, String nome, String inicial, boolean voce, boolean criador, long compras, int xp,
      String foto) {}

  public record Podio(Long eventoId, String grupo, String codigo, boolean aberto, int tamanho, int vagas, long compras,
      int meta, boolean metaBatida, boolean largou, boolean acabou, List<Jogador> jogadores) {}

  @Transactional(readOnly = true)
  public Podio podio(Long eventoId, String email) {
    var usuario = usuarios.findByEmail(email).orElseThrow();
    var evento = eventos.findById(eventoId).filter(e -> e.tipo == TipoEvento.COMUNIDADE)
        .orElseThrow(() -> new IllegalArgumentException("Evento indisponível."));
    var minha = participantes.findByEventoIdAndUsuarioId(eventoId, usuario.getId())
        .filter(p -> p.grupoId != null).orElseThrow(() -> new IllegalStateException("Entre num grupo para ver o pódio."));
    var grupo = grupos.findById(minha.grupoId).orElseThrow();
    var regra = comunidade.regras(eventoId);
    var membros = participantes.findByGrupoIdOrderByEntrouEmAsc(grupo.id);
    record Linha(EventoParticipante p, Usuario u, long compras, int xp) {}
    var linhas = membros.stream().map(m -> {
      var u = usuarios.findById(m.usuarioId).orElseThrow();
      long compras = pedidos.comprasAprovadasEntre(List.of(u.getId()), evento.inicio, evento.fim);
      return new Linha(m, u, compras, eventosSemanais.xpDoEvento(evento, u.getId()));
    }).sorted(Comparator.comparingInt(Linha::xp).reversed().thenComparing(Comparator.comparingLong(Linha::compras).reversed())
        .thenComparing(l -> l.p().entrouEm)).toList();
    long total = linhas.stream().mapToLong(Linha::compras).sum();
    var agora = java.time.LocalDateTime.now();
    var jogadores = new java.util.ArrayList<Jogador>();
    for (int i = 0; i < linhas.size(); i++) {
      var l = linhas.get(i);
      String nome = NomeExibicao.publico(l.u().getNomeExibicao(), l.u().getNome());
      String foto = l.u().getFotoPerfil() == null ? null : "/api/account/events/" + eventoId + "/group-photo/"
          + l.u().getPerfilCodigo() + "?v=" + FotoPerfilService.versao(l.u());
      jogadores.add(new Jogador(i + 1, nome, nome.substring(0, 1).toUpperCase(java.util.Locale.ROOT),
          l.u().getId().equals(usuario.getId()), grupo.criadorId.equals(l.u().getId()), l.compras(), l.xp(), foto));
    }
    return new Podio(eventoId, grupo.nome, grupo.codigo, grupo.aberto, regra.tamanhoGrupo,
        Math.max(0, regra.tamanhoGrupo - jogadores.size()), total, regra.metaGrupoPedidos, total >= regra.metaGrupoPedidos,
        !agora.isBefore(evento.inicio), !agora.isBefore(evento.fim), jogadores);
  }

  /** Foto de um colega: só abre se quem pede e o dono da foto estão no mesmo grupo deste evento. */
  @Transactional(readOnly = true)
  public Path foto(Long eventoId, String email, String perfilCodigo) {
    var usuario = usuarios.findByEmail(email).orElseThrow();
    var dono = usuarios.findByPerfilCodigo(perfilCodigo).orElseThrow(() -> new AccessDeniedException("Foto indisponível."));
    Long meu = participantes.findByEventoIdAndUsuarioId(eventoId, usuario.getId()).map(p -> p.grupoId).orElse(null);
    Long dele = participantes.findByEventoIdAndUsuarioId(eventoId, dono.getId()).map(p -> p.grupoId).orElse(null);
    if (meu == null || !meu.equals(dele)) throw new AccessDeniedException("Foto indisponível.");
    return fotos.abrirDe(dono);
  }
}
