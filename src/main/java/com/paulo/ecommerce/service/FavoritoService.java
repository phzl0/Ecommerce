package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.store.StoreProductCardResponse;
import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.Favorito;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Usuario;
import com.paulo.ecommerce.repository.FavoritoRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Produtos guardados para ver depois. Favoritar uma variação guarda a família (o card da loja). */
@Service
public class FavoritoService {
  static final int LIMITE = 200;
  private final FavoritoRepository favoritos;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final ProdutoService catalogo;
  private final StorefrontService vitrine;
  /** Conta a ação nas missões do passe depois de gravada (MissoesContaService). */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.context.ApplicationEventPublisher eventosPasse;

  public FavoritoService(FavoritoRepository favoritos, ProdutoRepository produtos, UsuarioRepository usuarios,
      ProdutoService catalogo, StorefrontService vitrine) {
    this.favoritos = favoritos;
    this.produtos = produtos;
    this.usuarios = usuarios;
    this.catalogo = catalogo;
    this.vitrine = vitrine;
  }

  @Transactional(readOnly = true)
  public List<Long> ids(String email) {
    return favoritos.findByUsuarioIdOrderByIdDesc(usuario(email).getId()).stream().map(f -> f.produtoId).toList();
  }

  /** Mais recentes primeiro. Produto fora da loja some da lista, mas volta se for publicado de novo. */
  @Transactional(readOnly = true)
  public List<StoreProductCardResponse> listar(String email) {
    var ids = ids(email);
    var porId = produtos.findAllById(ids).stream().collect(Collectors.toMap(Produto::getId, Function.identity()));
    return vitrine.cards(ids.stream().map(porId::get).filter(Objects::nonNull).filter(catalogo::disponivelNaLoja).toList());
  }

  @Transactional
  public void adicionar(String email, Long produtoId) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    Long raiz = raiz(produtoId);
    if (favoritos.findByUsuarioIdAndProdutoId(usuario.getId(), raiz).isPresent()) return;
    if (favoritos.countByUsuarioId(usuario.getId()) >= LIMITE)
      throw new IllegalArgumentException("Você chegou ao limite de " + LIMITE + " favoritos. Remova algum para guardar outro.");
    var favorito = new Favorito();
    favorito.usuarioId = usuario.getId();
    favorito.produtoId = raiz;
    favorito.criadoEm = LocalDateTime.now();
    favoritos.save(favorito);
    if (eventosPasse != null)
      eventosPasse.publishEvent(new AcaoPasseEvento(email, com.paulo.ecommerce.model.PasseAcaoTipo.FAVORITE_ADDED, "produto-" + raiz));
  }

  @Transactional
  public void remover(String email, Long produtoId) {
    var usuario = usuarios.findLockedByEmail(email).orElseThrow();
    Long raiz = produtos.findById(produtoId)
        .map(p -> p.getProdutoPrincipalId() == null ? p.getId() : p.getProdutoPrincipalId()).orElse(produtoId);
    favoritos.findByUsuarioIdAndProdutoId(usuario.getId(), raiz).ifPresent(favoritos::delete);
  }

  private Long raiz(Long produtoId) {
    var produto = produtos.findById(produtoId).filter(catalogo::disponivelNaLoja)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", produtoId));
    return produto.getProdutoPrincipalId() == null ? produto.getId() : produto.getProdutoPrincipalId();
  }

  private Usuario usuario(String email) {
    return usuarios.findByEmail(email).orElseThrow();
  }
}
