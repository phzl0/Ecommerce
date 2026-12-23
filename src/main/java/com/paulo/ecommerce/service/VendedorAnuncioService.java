package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.Produto;
import com.paulo.ecommerce.model.Vendedor;
import com.paulo.ecommerce.repository.CategoriaRepository;
import com.paulo.ecommerce.repository.ProdutoRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Anúncios do vendedor terceiro (marketplace, etapa 2). O vendedor cadastra produto físico, sem variações, e
 * escolhe quem envia. Preço e estoque passam pelas mesmas validações do admin (ProdutoService/EstoqueService);
 * XP extra, destaque, custo, Pix e promoções da loja ficam só com a LEVEL.
 */
@Service
public class VendedorAnuncioService {
  private final ProdutoRepository produtos;
  private final ProdutoService produtoService;
  private final EstoqueService estoque;
  private final CategoriaRepository categorias;

  public VendedorAnuncioService(ProdutoRepository produtos, ProdutoService produtoService, EstoqueService estoque,
      CategoriaRepository categorias) {
    this.produtos = produtos;
    this.produtoService = produtoService;
    this.estoque = estoque;
    this.categorias = categorias;
  }

  /** O que o formulário do painel manda. Estoque só vale na criação; depois, ajuste com motivo. */
  public record Formulario(Long id, String nome, String marca, String modelo, Long categoriaId, String descricaoCurta,
      String descricao, String fichaTecnica, BigDecimal preco, Integer estoque, Integer garantiaMeses, BigDecimal pesoKg,
      BigDecimal comprimentoCm, BigDecimal larguraCm, BigDecimal alturaCm, Produto.Envio envioPor, boolean publicar) {
    public static Formulario vazio() {
      return new Formulario(null, "", "", "", null, "", "", "", null, 1, null, null, null, null, null,
          Produto.Envio.VENDEDOR, true);
    }
    static Formulario de(Produto p) {
      return new Formulario(p.getId(), p.getNome(), p.getMarca(), p.getModelo(),
          p.getCategoria() == null ? null : p.getCategoria().getId(), p.getDescricaoCurta(), p.getDescricao(),
          p.getFichaTecnica(), p.getPreco(), p.getEstoque(), p.getGarantiaMeses(), p.getPesoKg(), p.getComprimentoCm(),
          p.getLarguraCm(), p.getAlturaCm(), p.getEnvioPor(), p.getPublicacao() == Produto.Publicacao.PUBLICADO);
    }
  }

  @Transactional(readOnly = true)
  public List<Produto> anuncios(Vendedor v) {
    return produtos.findByVendedorIdAndProdutoPrincipalIdIsNullOrderByIdDesc(v.getId());
  }

  @Transactional(readOnly = true)
  public long ativos(Vendedor v) {
    return produtos.countByVendedorIdAndAtivoTrue(v.getId());
  }

  @Transactional(readOnly = true)
  public Formulario formulario(Vendedor v, Long id) {
    return Formulario.de(doVendedor(v, id));
  }

  /** Produto de outro vendedor (ou da LEVEL) responde como inexistente. */
  @Transactional(readOnly = true)
  public Produto doVendedor(Vendedor v, Long id) {
    var p = produtos.findById(id).orElseThrow(() -> new IllegalArgumentException("Anúncio não encontrado."));
    if (p.getVendedor() == null || !p.getVendedor().getId().equals(v.getId()))
      throw new IllegalArgumentException("Anúncio não encontrado.");
    return p;
  }

  @Transactional
  public Produto salvar(Vendedor v, Formulario f, String imagemUrl) {
    if (!v.aprovado()) throw new IllegalArgumentException("Sua loja não está aprovada para anunciar.");
    texto(f.nome(), 10, 120, "Título");
    texto(f.descricao(), 30, 5000, "Descrição");
    if (f.categoriaId() == null) throw new IllegalArgumentException("Escolha a categoria.");
    var categoria = categorias.findById(f.categoriaId()).orElseThrow(() -> new IllegalArgumentException("Categoria inválida."));
    if (f.preco() == null || f.preco().compareTo(new BigDecimal("1.00")) < 0 || f.preco().compareTo(new BigDecimal("100000")) > 0)
      throw new IllegalArgumentException("Preço: de R$ 1,00 a R$ 100.000,00.");
    if (f.pesoKg() == null) throw new IllegalArgumentException("Informe o peso da embalagem (calcula o frete).");

    Produto p;
    Integer estoqueOriginal;
    if (f.id() == null) {
      if (imagemUrl == null) throw new IllegalArgumentException("Envie ao menos uma foto do produto.");
      if (f.estoque() == null || f.estoque() < 0 || f.estoque() > 100000) throw new IllegalArgumentException("Estoque: de 0 a 100.000.");
      p = new Produto();
      p.setVendedor(v);
      p.setTipo(Produto.Tipo.FISICO);
      p.setEstoque(f.estoque());
      p.setSku("V" + v.getId() + "-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT));
      estoqueOriginal = null;
    } else {
      var atual = doVendedor(v, f.id());
      p = new Produto();
      p.setId(atual.getId());
      p.setVendedor(v);
      p.setTipo(atual.getTipo());
      p.setSku(atual.getSku());
      p.setEstoque(atual.getEstoque());
      p.setDestaque(atual.isDestaque());
      p.setXpExtra(atual.getXpExtra());
      p.setXpExtraInicio(atual.getXpExtraInicio());
      p.setXpExtraFim(atual.getXpExtraFim());
      estoqueOriginal = atual.getEstoque();
    }
    p.setNome(f.nome().strip());
    p.setMarca(opcional(f.marca(), 80));
    p.setModelo(opcional(f.modelo(), 80));
    p.setCategoria(categoria);
    p.setDescricaoCurta(opcional(f.descricaoCurta(), 180));
    p.setDescricao(f.descricao().strip());
    p.setFichaTecnica(f.fichaTecnica());
    p.setPreco(f.preco().setScale(2, java.math.RoundingMode.HALF_UP));
    p.setGarantiaMeses(f.garantiaMeses());
    p.setPesoKg(f.pesoKg());
    p.setComprimentoCm(f.comprimentoCm());
    p.setLarguraCm(f.larguraCm());
    p.setAlturaCm(f.alturaCm());
    p.setEnvioPor(f.envioPor());
    p.setPublicacao(f.publicar() ? Produto.Publicacao.PUBLICADO : Produto.Publicacao.DESATIVADO);
    if (imagemUrl != null) p.setImagemUrl(imagemUrl);
    var salvo = produtoService.salvarCadastro(p, estoqueOriginal, v.getUsuario().getEmail());
    if (f.id() != null) {
      // O cadastro do admin não troca dono nem quem envia: o vendedor troca aqui.
      var gravado = produtos.findById(salvo.getId()).orElseThrow();
      gravado.setEnvioPor(f.envioPor());
      gravado.setVendedor(v);
    }
    return salvo;
  }

  @Transactional
  public void ajustarEstoque(Vendedor v, Long id, int delta, String motivo) {
    var p = doVendedor(v, id);
    estoque.ajustar(p.getId(), delta, p.getEstoqueMinimo(), motivo, v.getUsuario().getEmail());
  }

  @Transactional
  public void publicar(Vendedor v, Long id, boolean publicar) {
    if (publicar && !v.aprovado()) throw new IllegalArgumentException("Sua loja não está aprovada para anunciar.");
    produtoService.definirVisibilidade(doVendedor(v, id).getId(), publicar);
  }

  /** Suspensão: tudo sai da vitrine; a aprovação devolve só o que o vendedor deixou publicado. */
  @Transactional
  @CacheEvict(value = {"produto", "produtos"}, allEntries = true)
  public void ocultarTudo(Long vendedorId) { produtos.ocultarDoVendedor(vendedorId); }

  @Transactional
  @CacheEvict(value = {"produto", "produtos"}, allEntries = true)
  public void reexibirTudo(Long vendedorId) { produtos.reexibirDoVendedor(vendedorId); }

  private static void texto(String valor, int min, int max, String campo) {
    int n = valor == null ? 0 : valor.strip().length();
    if (n < min || n > max) throw new IllegalArgumentException(campo + ": de " + min + " a " + max + " caracteres.");
  }

  private static String opcional(String valor, int max) {
    if (valor == null || valor.isBlank()) return null;
    if (valor.strip().length() > max) throw new IllegalArgumentException("Texto acima de " + max + " caracteres.");
    return valor.strip();
  }
}
