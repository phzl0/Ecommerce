package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Favorito;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FavoritoRepository extends JpaRepository<Favorito, Long> {
  List<Favorito> findByUsuarioIdOrderByIdDesc(Long usuarioId);
  Optional<Favorito> findByUsuarioIdAndProdutoId(Long usuarioId, Long produtoId);
  long countByUsuarioId(Long usuarioId);
}
