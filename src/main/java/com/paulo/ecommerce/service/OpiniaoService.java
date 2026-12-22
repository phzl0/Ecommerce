package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.AnexoCliente;
import com.paulo.ecommerce.model.Avaliacao;
import com.paulo.ecommerce.model.AvaliacaoVoto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.AvaliacaoRepository;
import com.paulo.ecommerce.repository.AvaliacaoVotoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Opiniões na página do produto: ordem, filtro por nota e voto "Foi útil". */
@Service
public class OpiniaoService {
  private static final int MAXIMO = 200;
  private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final AvaliacaoRepository avaliacoes;
  private final AvaliacaoVotoRepository votos;
  private final UsuarioRepository usuarios;
  private final ProdutoService produtos;
  private final AnexoService anexos;
  private final PerfilPublicoService perfis;

  public OpiniaoService(AvaliacaoRepository avaliacoes, AvaliacaoVotoRepository votos, UsuarioRepository usuarios,
      ProdutoService produtos, AnexoService anexos, PerfilPublicoService perfis) {
    this.avaliacoes = avaliacoes;
    this.votos = votos;
    this.usuarios = usuarios;
    this.produtos = produtos;
    this.anexos = anexos;
    this.perfis = perfis;
  }

  /** {@code propria}: escrita por quem está vendo, que não vota nela. */
  public record Opiniao(Long id, String autor, int nota, String comentario, String criadoEm, List<Long> fotos,
      long uteis, boolean votada, boolean propria, String perfil, String moldura, int nivel) {}

  public record Pagina(List<Opiniao> itens, long total) {}

  public record Voto(long uteis, boolean votada) {}

  /** {@code nota} null = todas. Empates seguem da mais nova para a mais antiga. */
  @Transactional(readOnly = true)
  public Pagina listar(Long produtoId, String ordem, Integer nota, int limite, String email) {
    var produto = produtos.buscarPorId(produtoId);
    if (!produtos.disponivelNaLoja(produto)) throw new RecursoNaoEncontradoException("Produto", produtoId);
    Long raiz = produto.getProdutoPrincipalId() == null ? produto.getId() : produto.getProdutoPrincipalId();
    var lista = avaliacoes.listarPorFamilia(raiz).stream().filter(a -> nota == null || a.getNota().equals(nota)).toList();
    if (lista.isEmpty()) return new Pagina(List.of(), 0);

    var ids = lista.stream().map(Avaliacao::getId).toList();
    Map<Long, Long> uteis = new HashMap<>();
    for (Object[] linha : votos.contar(ids)) uteis.put((Long) linha[0], (Long) linha[1]);
    Comparator<Avaliacao> criterio = switch (ordem) {
      case "uteis" -> Comparator.comparingLong((Avaliacao a) -> uteis.getOrDefault(a.getId(), 0L)).reversed();
      case "maior-nota" -> Comparator.comparing(Avaliacao::getNota).reversed();
      case "menor-nota" -> Comparator.comparing(Avaliacao::getNota);
      case "recentes" -> (a, b) -> 0; // já vem da consulta nesta ordem
      default -> throw new IllegalArgumentException("Ordem de avaliações inválida.");
    };
    var pagina = lista.stream().sorted(criterio).limit(Math.max(1, Math.min(limite, MAXIMO))).toList();

    var idsPagina = pagina.stream().map(Avaliacao::getId).toList();
    Long cliente = email == null ? null : usuarios.findByEmail(email).map(Usuario::getId).orElse(null);
    Set<Long> votadas = cliente == null ? Set.of() : votos.votadas(cliente, idsPagina);
    var fotos = anexos.de(AnexoCliente.Contexto.AVALIACAO, idsPagina);
    var cartoes = perfis.cartoes(pagina.stream().map(Avaliacao::getUsuario).toList());
    return new Pagina(pagina.stream().map(a -> { var c = cartoes.get(a.getUsuario().getId()); return new Opiniao(a.getId(), c.nome(),
        a.getNota(), a.getComentario(), a.getCriadoEm() == null ? "" : a.getCriadoEm().format(DIA),
        fotos.getOrDefault(a.getId(), List.of()), uteis.getOrDefault(a.getId(), 0L), votadas.contains(a.getId()),
        a.getUsuario().getId().equals(cliente), c.codigo(), c.moldura(), c.nivel()); }).toList(), lista.size());
  }

  /** Repetir o pedido não muda nada. A trava na conta evita dois votos em cliques simultâneos. */
  @Transactional
  public Voto votar(Long avaliacaoId, String email, boolean util) {
    Long cliente = usuarios.findLockedByEmail(email).orElseThrow().getId();
    var avaliacao = avaliacoes.findById(avaliacaoId)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Avaliação", avaliacaoId));
    if (avaliacao.getUsuario().getId().equals(cliente))
      throw new IllegalArgumentException("Você não pode marcar a sua própria avaliação como útil.");
    var atual = votos.findByAvaliacaoIdAndUsuarioId(avaliacaoId, cliente);
    if (util && atual.isEmpty()) {
      var voto = new AvaliacaoVoto();
      voto.avaliacaoId = avaliacaoId;
      voto.usuarioId = cliente;
      voto.criadoEm = LocalDateTime.now();
      votos.save(voto);
    } else if (!util) atual.ifPresent(votos::delete);
    return new Voto(votos.countByAvaliacaoId(avaliacaoId), util);
  }
}
