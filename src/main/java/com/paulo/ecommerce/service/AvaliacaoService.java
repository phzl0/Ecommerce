package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.*;
import com.paulo.ecommerce.repository.*;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvaliacaoService {

  @org.springframework.beans.factory.annotation.Autowired private PedidoRepository pedidos;
  @org.springframework.beans.factory.annotation.Autowired private PasseMissaoAcaoRepository recibos;
  private final AvaliacaoRepository avaliacaoRepository;
  private final ProdutoRepository produtoRepository;
  private final UsuarioRepository usuarioRepository;
  private final PasseService passeService;

  public AvaliacaoService(
      AvaliacaoRepository avaliacaoRepository,
      ProdutoRepository produtoRepository,
      UsuarioRepository usuarioRepository,
      PasseService passeService) {
    this.avaliacaoRepository = avaliacaoRepository;
    this.produtoRepository = produtoRepository;
    this.usuarioRepository = usuarioRepository;
    this.passeService = passeService;
  }

  @org.springframework.beans.factory.annotation.Autowired private AnexoService anexos;

  /** {@code fotos} é a lista final da avaliação; null mantém as que já estavam. */
  @Transactional
  public Avaliacao avaliar(Long produtoId, String emailUsuario, Integer nota, String comentario, List<Long> fotos) {
    var avaliacao = avaliar(produtoId, emailUsuario, nota, comentario);
    if (fotos != null)
      anexos.substituir(avaliacao.getUsuario().getId(), fotos, AnexoCliente.Contexto.AVALIACAO, avaliacao.getId());
    return avaliacao;
  }

  @Transactional
  public Avaliacao avaliar(Long produtoId, String emailUsuario, Integer nota, String comentario) {
    Usuario usuario =
        usuarioRepository
            .findByEmail(emailUsuario)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Usuário", 0L));

    Produto produto =
        produtoRepository
            .findById(produtoId)
            .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", produtoId));

    if (nota == null || nota < 1 || nota > 5 || (comentario != null && comentario.length() > 500))
      throw new IllegalArgumentException("Avaliação inválida.");
    boolean comprado =
        pedidos.findByUsuarioIdOrderByDataPedidoDesc(usuario.getId()).stream()
            .anyMatch(
                p ->
                    p.getStatus() != Pedido.Status.CANCELADO
                        && p.getPagamento() != null
                        && p.getPagamento().getStatus() == Pagamento.StatusPagamento.APROVADO
                        && p.getItens().stream()
                            .anyMatch(i -> i.getProduto().getId().equals(produtoId)));
    if (!comprado)
      throw new IllegalArgumentException(
          "Avaliações são permitidas para produtos de compras aprovadas desta conta.");
    // XP só na primeira avaliação do produto, mesmo que o cliente exclua e avalie de novo (etapa D3).
    boolean primeira =
        !avaliacaoRepository.existsByUsuarioIdAndProdutoId(usuario.getId(), produtoId)
            && !recibos.existsByUsuarioIdAndReferencia(usuario.getId(), "review-" + produtoId);
    // Atualiza se já avaliou, cria se não
    Avaliacao avaliacao =
        avaliacaoRepository
            .findByUsuarioIdAndProdutoId(usuario.getId(), produtoId)
            .orElse(new Avaliacao());

    avaliacao.setUsuario(usuario);
    avaliacao.setProduto(produto);
    avaliacao.setNota(nota);
    avaliacao.setComentario(comentario);

    Avaliacao salva = avaliacaoRepository.save(avaliacao);
    if (primeira)
      passeService.registrarAcao(
          emailUsuario, PasseAcaoTipo.REVIEW_SUBMITTED, 1, "review-" + produtoId);
    return salva;
  }

  /** Produto do pedido que o cliente pode avaliar, com a nota já dada (ou null). */
  public record ItemAvaliacao(Long produtoId, String nome, String imagem, Integer nota, String comentario, List<Long> fotos) {}

  /**
   * Pedido de avaliação após a entrega (padrão de marketplace): produto físico depois de
   * entregue; pedido só digital depois do pagamento aprovado. Troca e recompensa ficam de fora.
   */
  public static boolean podePedirAvaliacao(Pedido p) {
    boolean pago = p.getPagamento() != null
        && p.getPagamento().getStatus() == Pagamento.StatusPagamento.APROVADO;
    if (!pago || p.getTemporadaPasseId() != null || p.getPedidoOrigemId() != null) return false;
    boolean fisico = p.getItens().stream().anyMatch(i -> i.getTipo() == Produto.Tipo.FISICO);
    return p.getStatus() == Pedido.Status.ENTREGUE
        || (!fisico && p.getStatus() == Pedido.Status.CONFIRMADO);
  }

  @Transactional(readOnly = true)
  public List<ItemAvaliacao> doPedido(Pedido p) {
    if (!podePedirAvaliacao(p)) return List.of();
    Long usuarioId = p.getUsuario().getId();
    var vistos = new java.util.LinkedHashMap<Long, ItemAvaliacao>();
    for (var i : p.getItens()) {
      Long produtoId = i.getProduto().getId();
      if (vistos.containsKey(produtoId)) continue;
      var a = avaliacaoRepository.findByUsuarioIdAndProdutoId(usuarioId, produtoId).orElse(null);
      vistos.put(produtoId, new ItemAvaliacao(produtoId, i.getNomeSnapshot(), i.getImagemSnapshot(),
          a == null ? null : a.getNota(), a == null ? null : a.getComentario(),
          a == null ? List.of() : anexos.de(AnexoCliente.Contexto.AVALIACAO, List.of(a.getId())).getOrDefault(a.getId(), List.of())));
    }
    return List.copyOf(vistos.values());
  }

  public List<Avaliacao> listarPorProduto(Long produtoId) {
    return avaliacaoRepository.findByProdutoIdOrderByCriadoEmDesc(produtoId);
  }

  /** Avaliações do produto principal e de suas variações, da mais nova para a mais antiga. */
  public List<Avaliacao> listarPorFamilia(Long raiz) {
    return avaliacaoRepository.listarPorFamilia(raiz);
  }

  public record Resumo(double media, long total) {}

  /** Nota média e total por produto principal, incluindo as variações. Sem avaliação = ausente. */
  public java.util.Map<Long, Resumo> resumoPorFamilia(java.util.Collection<Long> familias) {
    var resumo = new java.util.HashMap<Long, Resumo>();
    if (familias.isEmpty()) return resumo;
    for (Object[] l : avaliacaoRepository.resumoPorFamilia(familias))
      resumo.put(((Number) l[0]).longValue(),
          new Resumo(Math.round(((Number) l[1]).doubleValue() * 10.0) / 10.0, ((Number) l[2]).longValue()));
    return resumo;
  }

  public Double mediaPorProduto(Long produtoId) {
    Double media = avaliacaoRepository.mediaNotasPorProduto(produtoId);
    return media != null ? Math.round(media * 10.0) / 10.0 : 0.0;
  }

  public long totalAvaliacoes(Long produtoId) {
    return avaliacaoRepository.countByProdutoId(produtoId);
  }

  public boolean usuarioJaAvaliou(Long produtoId, String emailUsuario) {
    return usuarioRepository
        .findByEmail(emailUsuario)
        .map(u -> avaliacaoRepository.existsByUsuarioIdAndProdutoId(u.getId(), produtoId))
        .orElse(false);
  }
}
