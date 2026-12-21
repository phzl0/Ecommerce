package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Avaliacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface AvaliacaoRepository extends JpaRepository<Avaliacao, Long> {
    /** Avaliações com foto, das mais novas para as mais antigas (conferência no admin). */
    @Query("select a from Avaliacao a join fetch a.usuario join fetch a.produto where exists (select x.id from AnexoCliente x where x.contexto = com.paulo.ecommerce.model.AnexoCliente.Contexto.AVALIACAO and x.referenciaId = a.id) order by a.id desc")
    List<Avaliacao> comFotos(org.springframework.data.domain.Pageable limite);


    List<Avaliacao> findByProdutoIdOrderByCriadoEmDesc(Long produtoId);

    @Query("select a from Avaliacao a join fetch a.usuario join a.produto p where p.id = :raiz or p.produtoPrincipalId = :raiz order by a.criadoEm desc, a.id desc")
    List<Avaliacao> listarPorFamilia(Long raiz);

    Optional<Avaliacao> findByUsuarioIdAndProdutoId(Long usuarioId, Long produtoId);

    boolean existsByUsuarioIdAndProdutoId(Long usuarioId, Long produtoId);

    @Query("select a from Avaliacao a join fetch a.produto where a.usuario.id = :usuarioId order by a.criadoEm desc, a.id desc")
    List<Avaliacao> minhas(Long usuarioId);

    @Query("SELECT AVG(a.nota) FROM Avaliacao a WHERE a.produto.id = :produtoId")
    Double mediaNotasPorProduto(Long produtoId);

    long countByProdutoId(Long produtoId);

    long countByUsuarioId(Long usuarioId);

    /** [id do produto principal, média, total], somando as variações de cada família. */
    @Query("""
        select coalesce(p.produtoPrincipalId, p.id), avg(a.nota), count(a) from Avaliacao a join a.produto p
        where p.id in :familias or p.produtoPrincipalId in :familias
        group by coalesce(p.produtoPrincipalId, p.id)
        """)
    List<Object[]> resumoPorFamilia(java.util.Collection<Long> familias);
}