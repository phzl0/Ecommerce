package com.paulo.ecommerce.service;

import com.paulo.ecommerce.exception.RecursoNaoEncontradoException;
import com.paulo.ecommerce.model.AvisoEstoque;
import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.repository.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "Avise-me quando chegar" e, só para quem pediu, aviso de favorito com desconto no Pix. */
@Service
@Transactional
public class AvisoProdutoService {
  static final int LIMITE = 50;
  private final AvisoEstoqueRepository avisos;
  private final FavoritoRepository favoritos;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final ProdutoService catalogo;
  private final NotificacaoService notificacoes;
  private final EmailService email;

  public AvisoProdutoService(AvisoEstoqueRepository avisos, FavoritoRepository favoritos, ProdutoRepository produtos,
      UsuarioRepository usuarios, ProdutoService catalogo, NotificacaoService notificacoes, EmailService email) {
    this.avisos = avisos;
    this.favoritos = favoritos;
    this.produtos = produtos;
    this.usuarios = usuarios;
    this.catalogo = catalogo;
    this.notificacoes = notificacoes;
    this.email = email;
  }

  // ── Avise-me quando chegar ──────────────────────────

  @Transactional(readOnly = true)
  public boolean pedido(String conta, Long produtoId) {
    return avisos.findByUsuarioIdAndProdutoId(usuarios.findByEmail(conta).orElseThrow().getId(), produtoId).isPresent();
  }

  public void pedir(String conta, Long produtoId) {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    var produto = produtos.findById(produtoId).filter(catalogo::disponivelNaLoja)
        .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", produtoId));
    if (avisos.findByUsuarioIdAndProdutoId(usuario.getId(), produtoId).isPresent()) return;
    if (produto.getEstoque() > 0) throw new IllegalArgumentException("Boa notícia: este produto já está em estoque. Atualize a página.");
    if (avisos.findByUsuarioId(usuario.getId()).size() >= LIMITE)
      throw new IllegalArgumentException("Você já pediu aviso de " + LIMITE + " produtos.");
    var aviso = new AvisoEstoque();
    aviso.usuarioId = usuario.getId();
    aviso.produtoId = produtoId;
    aviso.criadoEm = LocalDateTime.now();
    avisos.save(aviso);
  }

  public void cancelar(String conta, Long produtoId) {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    avisos.findByUsuarioIdAndProdutoId(usuario.getId(), produtoId).ifPresent(avisos::delete);
  }

  @Transactional(readOnly = true)
  public List<Long> paraAvisar() {
    return avisos.paraAvisar(PageRequest.of(0, 200));
  }

  /** Avisa uma vez e apaga o pedido. */
  public void avisarEstoque(Long id) {
    var aviso = avisos.findById(id).orElse(null);
    if (aviso == null) return;
    var produto = produtos.findById(aviso.produtoId).orElse(null);
    if (produto == null || produto.getEstoque() <= 0 || !catalogo.disponivelNaLoja(produto)) return;
    var usuario = usuarios.findById(aviso.usuarioId).orElseThrow();
    avisos.delete(aviso);
    if (usuario.isBloqueado()) return;
    notificacoes.registrar(usuario.getId(), "Voltou ao estoque", curto(produto.nomeCompra()), "/produto/" + produto.getId());
    email.enviarAvisoEstoque(usuario, produto.nomeCompra(), produto.getId());
  }

  // ── Favorito com desconto ───────────────────────────

  @Transactional(readOnly = true)
  public boolean querDesconto(String conta) {
    return usuarios.findByEmail(conta).orElseThrow().getAvisoDescontoEm() != null;
  }

  public void definirDesconto(String conta, boolean quer) {
    var usuario = usuarios.findLockedByEmail(conta).orElseThrow();
    if (quer == (usuario.getAvisoDescontoEm() != null)) return;
    usuario.setAvisoDescontoEm(quer ? LocalDateTime.now() : null);
    // Descontos que já estão no ar o cliente vê na própria lista: só os próximos viram e-mail.
    if (quer) favoritos.findByUsuarioIdOrderByIdDesc(usuario.getId()).forEach(f -> f.descontoAvisado = menorPix(f.produtoId));
  }

  @Transactional(readOnly = true)
  public List<Long> queremDesconto() {
    return usuarios.queremAvisoDeDesconto();
  }

  public record Oferta(Long produtoId, String nome, BigDecimal preco) {}

  /** Junta num só e-mail os favoritos que entraram em desconto ou baixaram ainda mais. */
  public void avisarDescontos(Long usuarioId) {
    var usuario = usuarios.findLockedById(usuarioId).orElse(null);
    if (usuario == null || usuario.getAvisoDescontoEm() == null || usuario.isBloqueado()) return;
    var ofertas = new ArrayList<Oferta>();
    for (var favorito : favoritos.findByUsuarioIdOrderByIdDesc(usuarioId)) {
      BigDecimal preco = menorPix(favorito.produtoId);
      boolean novo = preco != null && (favorito.descontoAvisado == null || preco.compareTo(favorito.descontoAvisado) < 0);
      favorito.descontoAvisado = preco;
      if (novo) ofertas.add(new Oferta(favorito.produtoId, produtos.findById(favorito.produtoId).orElseThrow().getNome(), preco));
    }
    if (ofertas.isEmpty()) return;
    notificacoes.registrar(usuarioId, "Favorito com desconto no Pix",
        curto(ofertas.size() == 1 ? ofertas.get(0).nome() : ofertas.size() + " produtos da sua lista baixaram de preço"),
        ofertas.size() == 1 ? "/produto/" + ofertas.get(0).produtoId() : "/conta/favoritos");
    email.enviarFavoritoComDesconto(usuario, ofertas);
  }

  /** Menor preço no Pix entre as opções à venda e em estoque; null = sem desconto agora. */
  private BigDecimal menorPix(Long raiz) {
    var principal = produtos.findById(raiz).filter(catalogo::disponivelNaLoja).orElse(null);
    if (principal == null) return null;
    return catalogo.familia(principal).stream().filter(Produto::publicado).filter(p -> p.getEstoque() > 0)
        .map(Produto::precoPix).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
  }

  private static String curto(String texto) {
    return texto.length() <= 300 ? texto : texto.substring(0, 299) + "…";
  }

  /** Cada cliente roda na própria transação: uma falha não impede os outros avisos. */
  @Component
  static class Rotina {
    private static final Logger log = LoggerFactory.getLogger(Rotina.class);
    private final AvisoProdutoService avisos;

    Rotina(AvisoProdutoService avisos) {
      this.avisos = avisos;
    }

    @Scheduled(fixedDelay = 10 * 60_000, initialDelay = 180_000)
    void estoque() {
      for (Long id : avisos.paraAvisar()) tentar("estoque " + id, () -> avisos.avisarEstoque(id));
    }

    @Scheduled(fixedDelay = 60 * 60_000, initialDelay = 240_000)
    void descontos() {
      for (Long id : avisos.queremDesconto()) tentar("desconto, cliente " + id, () -> avisos.avisarDescontos(id));
    }

    private void tentar(String qual, Runnable aviso) {
      try {
        aviso.run();
      } catch (RuntimeException e) {
        log.warn("Aviso não enviado ({}): {}", qual, e.getMessage());
      }
    }
  }
}
