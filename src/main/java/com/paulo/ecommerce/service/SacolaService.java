package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.SacolaItem;
import com.paulo.ecommerce.repository.ProdutoRepository;
import com.paulo.ecommerce.repository.SacolaItemRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sacola guardada na conta, igual em todos os aparelhos. Guarda só produto e quantidade: nome, foto
 * e preço saem do catálogo a cada leitura, e o checkout continua conferindo preço e estoque.
 */
@Service
public class SacolaService {
  static final int LIMITE_ITENS = 100;
  private final SacolaItemRepository sacola;
  private final ProdutoRepository produtos;
  private final UsuarioRepository usuarios;
  private final ProdutoService catalogo;

  public SacolaService(SacolaItemRepository sacola, ProdutoRepository produtos, UsuarioRepository usuarios, ProdutoService catalogo) {
    this.sacola = sacola;
    this.produtos = produtos;
    this.usuarios = usuarios;
    this.catalogo = catalogo;
  }

  public record Entrada(Long id, int quantity, boolean salvo) {
    Guardado guardado() {
      return new Guardado(quantity, salvo);
    }
  }

  /** Quantidade e se está salvo para depois (fora da compra). */
  private record Guardado(int quantidade, boolean salvo) {
    /** O mesmo produto em duas listas: fica a maior quantidade, e só continua salvo se estava nas duas. */
    Guardado com(Guardado outro) {
      return new Guardado(Math.max(quantidade, outro.quantidade), salvo && outro.salvo);
    }
  }

  public record Item(Long id, String nome, BigDecimal preco, String imagemUrl, int quantity, boolean salvo) {}

  @Transactional(readOnly = true)
  public List<Item> listar(String email) {
    return itens(usuarios.findByEmail(email).orElseThrow().getId());
  }

  /** Ao entrar na conta: soma o que o visitante escolheu ao que já estava guardado (fica a maior quantidade). */
  @Transactional
  public List<Item> juntar(String email, List<Entrada> visitante) {
    Long usuario = usuarios.findLockedByEmail(email).orElseThrow().getId();
    Map<Long, Guardado> quantidades = new LinkedHashMap<>();
    sacola.findByUsuarioIdOrderById(usuario).forEach(i -> quantidades.put(i.produtoId, new Guardado(i.quantidade, i.salvo)));
    validar(visitante).forEach((id, quantidade) -> quantidades.merge(id, quantidade, Guardado::com));
    gravar(usuario, quantidades);
    return itens(usuario);
  }

  @Transactional
  public void substituir(String email, List<Entrada> itens) {
    gravar(usuarios.findLockedByEmail(email).orElseThrow().getId(), validar(itens));
  }

  private Map<Long, Guardado> validar(List<Entrada> itens) {
    if (itens == null || itens.size() > LIMITE_ITENS)
      throw new IllegalArgumentException("O carrinho aceita até " + LIMITE_ITENS + " produtos diferentes.");
    Map<Long, Guardado> quantidades = new LinkedHashMap<>();
    for (var item : itens) {
      if (item == null || item.id() == null || item.quantity() < 1 || item.quantity() > 999)
        throw new IllegalArgumentException("Confira os produtos e as quantidades do carrinho.");
      quantidades.merge(item.id(), item.guardado(), Guardado::com);
    }
    return quantidades;
  }

  private void gravar(Long usuario, Map<Long, Guardado> quantidades) {
    var existentes = new HashSet<Long>();
    for (var item : sacola.findByUsuarioIdOrderById(usuario)) {
      Guardado guardado = quantidades.get(item.produtoId);
      if (guardado == null) sacola.delete(item);
      else {
        item.quantidade = guardado.quantidade();
        item.salvo = guardado.salvo();
        existentes.add(item.produtoId);
      }
    }
    var noCatalogo = new HashSet<Long>();
    produtos.findAllById(quantidades.keySet()).forEach(p -> noCatalogo.add(p.getId()));
    quantidades.forEach((produto, guardado) -> {
      if (existentes.contains(produto) || !noCatalogo.contains(produto)) return;
      var novo = new SacolaItem();
      novo.usuarioId = usuario;
      novo.produtoId = produto;
      novo.quantidade = guardado.quantidade();
      novo.salvo = guardado.salvo();
      sacola.save(novo);
    });
  }

  private List<Item> itens(Long usuario) {
    return sacola.findByUsuarioIdOrderById(usuario).stream().map(i -> produtos.findById(i.produtoId)
        .filter(catalogo::disponivelNaLoja).map(p -> item(p, i)).orElse(null)).filter(Objects::nonNull).toList();
  }

  private Item item(Produto produto, SacolaItem guardado) {
    Produto raiz = produto.getProdutoPrincipalId() == null ? produto
        : produtos.findById(produto.getProdutoPrincipalId()).orElse(produto);
    String opcao = produto.opcao();
    String imagem = produto.getImagemUrl() == null || produto.getImagemUrl().isBlank() ? raiz.getImagemUrl() : produto.getImagemUrl();
    return new Item(produto.getId(), raiz.getNome() + (opcao == null || opcao.isBlank() ? "" : " · " + opcao),
        produto.getPreco(), imagem, guardado.quantidade, guardado.salvo);
  }
}
