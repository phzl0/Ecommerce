package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Produto;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProdutoRepository extends JpaRepository<Produto, Long> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select x from Produto x where x.id = :value")
  java.util.Optional<Produto> findLockedById(
      @org.springframework.data.repository.query.Param("value") Long value);

  List<Produto> findByProdutoPrincipalIdOrderByIdAsc(Long principal);
  /** Marketplace: anúncios de um vendedor (só os principais). */
  List<Produto> findByVendedorIdAndProdutoPrincipalIdIsNullOrderByIdDesc(Long vendedorId);
  long countByVendedorIdAndAtivoTrue(Long vendedorId);
  /** Loja suspensa: os anúncios saem da vitrine sem perder a escolha de publicação do vendedor. */
  @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("update Produto p set p.ativo = false where p.vendedor.id = :vendedorId")
  int ocultarDoVendedor(Long vendedorId);
  @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("update Produto p set p.ativo = true where p.vendedor.id = :vendedorId and p.publicacao = 'PUBLICADO'")
  int reexibirDoVendedor(Long vendedorId);
  @Query("select p from Produto p where p.id=:principal or p.produtoPrincipalId=:principal order by p.id")
  List<Produto> familia(Long principal);
  /** Famílias inteiras (principal e variações) de vários produtos numa consulta só, com a categoria. */
  @Query("select p from Produto p left join fetch p.categoria where p.id in :principais or p.produtoPrincipalId in :principais")
  List<Produto> familias(java.util.Collection<Long> principais);
  /** Uma linha por SKU publicado: produto principal, nome, marca, código, modelo, cor e categoria. */
  @Query("""
    select p.id, p.nome, coalesce(s.marca, p.marca), s.sku, s.modelo, s.cor, c.nome
    from Produto p join Produto s on (s.id = p.id or s.produtoPrincipalId = p.id) left join p.categoria c
    where p.produtoPrincipalId is null and p.ativo = true and p.publicacao = 'PUBLICADO'
      and s.ativo = true and s.publicacao = 'PUBLICADO'
    order by p.id, s.id
    """)
  List<Object[]> textosDeBusca();

  /** Uma linha por SKU publicado, com o que os filtros do catálogo usam (ver FacetasService). */
  @Query("""
    select p.id, c.id, c.nome, coalesce(s.marca, p.marca), s.tipo, s.cor, s.tamanho, s.preco,
      s.precoPromocional, s.promocaoInicio, s.promocaoFim, p.tipo
    from Produto p join Produto s on (s.id = p.id or s.produtoPrincipalId = p.id) left join p.categoria c
    where p.produtoPrincipalId is null and p.ativo = true and p.publicacao = 'PUBLICADO'
      and s.ativo = true and s.publicacao = 'PUBLICADO'
    order by p.id, s.id
    """)
  List<Object[]> skusDaLoja();

  /** {@code notaMinima} 0 = qualquer nota. Mudou uma condição aqui, mude também em FacetasService. */
  String FILTRO = """
    from Produto p where (:comBusca=false or p.id in :achados) and p.produtoPrincipalId is null and p.ativo=true and p.publicacao='PUBLICADO'
    and (:categoriaId is null or p.categoria.id=:categoriaId)
    and exists(select s.id from Produto s where (s.id=p.id or s.produtoPrincipalId=p.id)
      and s.ativo=true and s.publicacao='PUBLICADO'
      and (:marca='' or lower(coalesce(s.marca,p.marca,''))=lower(:marca))
      and (:pix=false or (s.precoPromocional is not null and (s.promocaoInicio is null or s.promocaoInicio<=:agora) and (s.promocaoFim is null or s.promocaoFim>:agora)))
      and (:cor='' or lower(coalesce(s.cor,''))=lower(:cor))
      and (:tamanho='' or lower(coalesce(s.tamanho,''))=lower(:tamanho))
      and (:tipo='' or str(s.tipo)=:tipo)
      and (:precoMin is null or s.preco>=:precoMin) and (:precoMax is null or s.preco<=:precoMax))
    and (:freteGratis=false or (p.tipo='FISICO' and (select min(v.preco) from Produto v where (v.id=p.id or v.produtoPrincipalId=p.id) and v.ativo=true and v.publicacao='PUBLICADO')>=:gratisAcima))
    and (:notaMinima=0.0 or (select avg(a.nota) from Avaliacao a where a.produto.id=p.id or a.produto.produtoPrincipalId=p.id)>=:notaMinima)
    """;
  @EntityGraph(attributePaths={"categoria"})
  @Query(value="select p " + FILTRO + """
    order by
    case when :ordem='preco-asc' then (select min(v.preco) from Produto v where (v.id=p.id or v.produtoPrincipalId=p.id) and v.ativo=true and v.publicacao='PUBLICADO') end asc,
    case when :ordem='preco-desc' then (select min(v.preco) from Produto v where (v.id=p.id or v.produtoPrincipalId=p.id) and v.ativo=true and v.publicacao='PUBLICADO') end desc,
    case when :ordem='recentes' then p.criadoEm end desc,
    case when :ordem='nome-desc' then p.nome end desc,
    case when :ordem='mais-vendidos' then (select coalesce(sum(i.quantidade),0) from ItemPedido i where (i.produto.id=p.id or i.produto.produtoPrincipalId=p.id) and i.pedido.status in ('CONFIRMADO','ENVIADO','ENTREGUE')) end desc,
    case when :ordem='avaliados' then (select coalesce(avg(a.nota),0) from Avaliacao a where a.produto.id=p.id or a.produto.produtoPrincipalId=p.id) end desc,
    case when :ordem='avaliados' then (select count(a) from Avaliacao a where a.produto.id=p.id or a.produto.produtoPrincipalId=p.id) end desc,
    case when :ordem='relevancia' then p.destaque end desc,p.nome asc,p.id asc
    """,countQuery="select count(p) "+FILTRO)
  Page<Produto> catalogo(boolean comBusca,java.util.Collection<Long> achados,String marca,boolean pix,java.time.LocalDateTime agora,boolean freteGratis,java.math.BigDecimal gratisAcima,Long categoriaId,java.math.BigDecimal precoMin,java.math.BigDecimal precoMax,String cor,String tamanho,String tipo,double notaMinima,String ordem,Pageable page);

  List<Produto> findByTipoOrderByNomeAsc(Produto.Tipo tipo);
  Optional<Produto> findBySku(String sku);
  Optional<Produto> findBySkuIgnoreCase(String sku);

  boolean existsByNomeIgnoreCase(String nome);

  @EntityGraph(attributePaths = {"categoria"})
  Page<Produto> findByAtivoTrue(Pageable pageable);

  @EntityGraph(attributePaths = {"categoria"})
  List<Produto> findByNomeContainingIgnoreCaseAndAtivoTrue(String nome);

  @EntityGraph(attributePaths = {"categoria"})
  List<Produto> findByCategoriaIdAndAtivoTrue(Long categoriaId);

  @EntityGraph(attributePaths = {"categoria"})
  Optional<Produto> findById(Long id);

  @Query(
      """
        SELECT p FROM Produto p
        LEFT JOIN FETCH p.categoria
        WHERE p.ativo = true
        AND (:categoriaId IS NULL OR p.categoria.id = :categoriaId)
        AND (:busca IS NULL OR LOWER(p.nome) LIKE LOWER(CONCAT('%',:busca,'%')))
        ORDER BY p.nome
        """)
  List<Produto> buscarComFiltros(
      @Param("categoriaId") Long categoriaId, @Param("busca") String busca);

  @Query("SELECT COUNT(p) FROM Produto p WHERE p.estoque = 0 AND p.ativo = true")
  long countSemEstoque();

  long countByAtivoTrue();

  long countByAtivoTrueAndEstoqueBetween(int minimo, int maximo);
  @Query("select count(p) from Produto p where p.ativo=true and p.estoque <= p.estoqueMinimo")
  long countAbaixoMinimo();

  @Query("""
      select produto from Produto produto
      where produto.ativo = true and (:produtoId is null or produto.id = :produtoId)
        and exists (
          select 1 from Pedido pedido join pedido.itens item join pedido.pagamento pagamento
          where pedido.usuario.id = :usuarioId and item.produto.id = produto.id
            and pedido.status <> 'CANCELADO' and pagamento.status = 'APROVADO')
        and not exists (
          select 1 from Avaliacao avaliacao
          where avaliacao.usuario.id = :usuarioId and avaliacao.produto.id = produto.id)
      order by produto.id
      """)
  List<Produto> buscarParaAvaliar(Long usuarioId, Long produtoId, Pageable limite);

  @EntityGraph(attributePaths = {"categoria"})
  @Query("""
      select p from Produto p
      where (p.sku is null or lower(p.sku) not like 'passe-mensal-%')
      and (:ativo is null or p.ativo = :ativo)
      and (:semEstoque = false or p.estoque = 0)
      and (:estoqueBaixo = false or p.estoque between 1 and p.estoqueMinimo and :limiteEstoque >= 0)
      and (:busca = '' or locate(lower(:busca), lower(p.nome)) > 0
        or locate(lower(:busca), lower(coalesce(p.sku, ''))) > 0)
      """)
  Page<Produto> buscarCatalogoAdmin(String busca, Boolean ativo, boolean semEstoque,
      boolean estoqueBaixo, int limiteEstoque, Pageable pagina);

  @Query(
      """
        SELECT p FROM Produto p
        WHERE p.ativo = true
        AND p.estoque > 0
        ORDER BY p.criadoEm DESC
        """)
  List<Produto> findMaisRecentes(Pageable pageable);

  @EntityGraph(attributePaths = {"categoria"})
  List<Produto> findByAtivoTrueAndDestaqueTrueOrderByAtualizadoEmDesc(Pageable pageable);
}
