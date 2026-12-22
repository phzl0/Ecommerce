package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.AvaliacaoRepository;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Perfil público do cliente (etapa 8): nome de exibição, moldura e conquistas, aberto pelo
 * "Ver perfil" das avaliações ou por um link que o próprio cliente compartilha.
 *
 * <p>Mostra só o que é do jogo: nunca e-mail, CPF, cidade, pedidos ou o que a pessoa comprou.
 * Perfil escondido, conta bloqueada, excluída ou da equipe responde como inexistente.
 */
@Service
public class PerfilPublicoService {
  /** Molduras ganhas pelo nível mais alto já alcançado no passe, em qualquer temporada. */
  public record Moldura(String chave, String nome, String raridade, int nivelMinimo) {}

  public static final List<Moldura> MOLDURAS = List.of(
      new Moldura("bronze", "Aro de Bronze", "comum", 1),
      new Moldura("prata", "Guarda de Prata", "raro", 10),
      new Moldura("runas", "Selo das Runas", "epico", 20),
      new Moldura("coroa", "Coroa do Campeão", "lendario", 30));

  /** Ao lado do nome numa avaliação. {@code codigo} vem nulo quando o perfil está escondido. */
  public record Cartao(String nome, String codigo, String moldura, int nivel) {}

  public record Selo(String nome, String evento, int multiplicador, String quando) {}

  public record Jogador(String nome, String inicial, String moldura, int nivelMaximo, List<String> molduras,
      String temporada, Integer nivelTemporada, String vip, String vipSelo, List<Selo> selos, long avaliacoes, String membroDesde) {}

  public record MolduraOpcao(String chave, String nome, String raridade, int nivelMinimo, boolean conquistada) {}

  public record Meu(String codigo, String nomeExibicao, String nomeSugerido, boolean publico, String moldura,
      String molduraAtual, String molduraNome, int nivelMaximo, List<MolduraOpcao> molduras) {}

  public record Alteracao(String nomeExibicao, Boolean publico, String moldura) {}

  private static final DateTimeFormatter MES = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"));
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final UsuarioRepository usuarios;
  private final PasseProgressoUsuarioRepository progressos;
  private final AvaliacaoRepository avaliacoes;
  private final PasseService passe;
  private final FidelidadeService fidelidade;
  private final EventoSemanalService eventos;
  private final NotificacaoService notificacoes;

  public PerfilPublicoService(UsuarioRepository usuarios, PasseProgressoUsuarioRepository progressos,
      AvaliacaoRepository avaliacoes, PasseService passe, FidelidadeService fidelidade,
      EventoSemanalService eventos, NotificacaoService notificacoes) {
    this.usuarios = usuarios;
    this.progressos = progressos;
    this.avaliacoes = avaliacoes;
    this.passe = passe;
    this.fidelidade = fidelidade;
    this.eventos = eventos;
    this.notificacoes = notificacoes;
  }

  /** Nome que os outros veem: o de exibição ou "Primeiro I.". */
  public static String nome(Usuario usuario) {
    return usuario.getNomeExibicao() != null ? usuario.getNomeExibicao() : StorefrontService.nomePublico(usuario.getNome());
  }

  static boolean visivel(Usuario u) {
    return u.isPerfilPublico() && u.getRole() == Usuario.Role.CLIENTE && u.getExcluidaEm() == null && !u.isBloqueado();
  }

  /** A escolhida, se ainda for conquistada; senão a melhor conquistada. */
  static String moldura(Usuario usuario, int nivelMaximo) {
    var conquistadas = MOLDURAS.stream().filter(m -> nivelMaximo >= m.nivelMinimo()).toList();
    return conquistadas.stream().filter(m -> m.chave().equals(usuario.getMoldura())).findFirst()
        .or(() -> conquistadas.stream().reduce((a, b) -> b)).map(Moldura::chave).orElse("bronze");
  }

  private Map<Long, Integer> niveis(Collection<Long> ids) {
    Map<Long, Integer> mapa = new HashMap<>();
    if (ids.isEmpty()) return mapa;
    for (Object[] linha : progressos.nivelMaximo(ids)) mapa.put((Long) linha[0], ((Number) linha[1]).intValue());
    return mapa;
  }

  /** Cartões dos autores de uma lista de avaliações, numa consulta só. */
  @Transactional(readOnly = true)
  public Map<Long, Cartao> cartoes(Collection<Usuario> autores) {
    var niveis = niveis(autores.stream().map(Usuario::getId).distinct().toList());
    Map<Long, Cartao> mapa = new HashMap<>();
    for (var u : autores) {
      int nivel = Math.max(1, niveis.getOrDefault(u.getId(), 1));
      mapa.put(u.getId(), visivel(u)
          ? new Cartao(nome(u), u.getPerfilCodigo(), moldura(u, nivel), nivel)
          : new Cartao(nome(u), null, null, nivel));
    }
    return mapa;
  }

  @Transactional(readOnly = true)
  public Optional<Jogador> jogador(String codigo) {
    if (codigo == null || !codigo.matches("[a-z0-9]{6,12}")) return Optional.empty();
    return usuarios.findByPerfilCodigo(codigo).filter(PerfilPublicoService::visivel).map(u -> {
      int nivelMaximo = Math.max(1, niveis(List.of(u.getId())).getOrDefault(u.getId(), 1));
      var temporada = passe.temporadaDisponivel();
      Integer nivelTemporada = temporada == null ? null : progressos
          .findByUsuarioIdAndTemporadaId(u.getId(), temporada.getId()).map(p -> p.getNivelAtual()).orElse(1);
      var selos = eventos.selosConquistados(u.getId()).stream()
          .map(e -> new Selo(e.selo, e.titulo, e.multiplicador, e.fim.format(DIA))).toList();
      String nome = nome(u);
      var vip = fidelidade.vipPublico(u.getId());
      return new Jogador(nome, nome.substring(0, 1).toUpperCase(Locale.ROOT), moldura(u, nivelMaximo), nivelMaximo,
          MOLDURAS.stream().filter(m -> nivelMaximo >= m.nivelMinimo()).map(Moldura::chave).toList(),
          temporada == null ? null : temporada.getNome(), nivelTemporada, "VIP " + vip.numero(), vip.selo(), selos,
          avaliacoes.countByUsuarioId(u.getId()), u.getCriadoEm() == null ? null : u.getCriadoEm().format(MES));
    });
  }

  @Transactional(readOnly = true)
  public Meu meu(String email) {
    return meu(usuarios.findByEmail(email).orElseThrow());
  }

  private Meu meu(Usuario u) {
    int nivelMaximo = Math.max(1, niveis(List.of(u.getId())).getOrDefault(u.getId(), 1));
    return new Meu(u.getPerfilCodigo(), u.getNomeExibicao(), StorefrontService.nomePublico(u.getNome()),
        u.isPerfilPublico(), u.getMoldura(), moldura(u, nivelMaximo),
        MOLDURAS.stream().filter(m -> m.chave().equals(moldura(u, nivelMaximo))).findFirst().orElseThrow().nome(), nivelMaximo,
        MOLDURAS.stream().map(m -> new MolduraOpcao(m.chave(), m.nome(), m.raridade(), m.nivelMinimo(),
            nivelMaximo >= m.nivelMinimo())).toList());
  }

  /** Campo nulo fica como está. Moldura vazia volta para "a melhor conquistada". */
  @Transactional
  public Meu salvar(String email, Alteracao alteracao) {
    var u = usuarios.findLockedByEmail(email).orElseThrow();
    String nome = alteracao.nomeExibicao() == null ? u.getNomeExibicao() : NomeExibicao.validar(alteracao.nomeExibicao());
    boolean publico = alteracao.publico() == null ? u.isPerfilPublico() : alteracao.publico();
    String moldura = u.getMoldura();
    if (alteracao.moldura() != null) {
      if (alteracao.moldura().isBlank()) moldura = null;
      else {
        int nivelMaximo = Math.max(1, niveis(List.of(u.getId())).getOrDefault(u.getId(), 1));
        var escolhida = MOLDURAS.stream().filter(m -> m.chave().equals(alteracao.moldura())).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Moldura inválida."));
        if (nivelMaximo < escolhida.nivelMinimo())
          throw new IllegalArgumentException("Essa moldura libera no nível " + escolhida.nivelMinimo() + " do passe.");
        moldura = escolhida.chave();
      }
    }
    u.definirPerfilPublico(nome, publico, moldura);
    return meu(u);
  }

  /** Admin tira um nome impróprio que passou pelo filtro. O cliente é avisado no Correio. */
  @Transactional
  public boolean removerNome(Long usuarioId) {
    var u = usuarios.findLockedById(usuarioId).orElseThrow();
    if (u.getNomeExibicao() == null) return false;
    u.removerNomeExibicao();
    notificacoes.registrar(u.getId(), "Nome de exibição removido",
        "Seu nome de exibição não segue as regras da loja e foi removido. Você pode escolher outro em Meu perfil.",
        "/perfil?aba=jogador");
    return true;
  }
}
