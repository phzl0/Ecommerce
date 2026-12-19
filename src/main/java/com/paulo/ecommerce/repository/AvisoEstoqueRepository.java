package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.AvisoEstoque;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AvisoEstoqueRepository extends JpaRepository<AvisoEstoque, Long> {
  List<AvisoEstoque> findByUsuarioId(Long usuarioId);
  Optional<AvisoEstoque> findByUsuarioIdAndProdutoId(Long usuarioId, Long produtoId);

  @Query("""
      select a.id from AvisoEstoque a, Produto p where p.id = a.produtoId and p.estoque > 0
        and p.ativo = true and p.publicacao = 'PUBLICADO' order by a.id
      """)
  List<Long> paraAvisar(Pageable limite);
}
