package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.ProdutoPergunta;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProdutoPerguntaRepository extends JpaRepository<ProdutoPergunta, Long> {
  Optional<ProdutoPergunta> findByUsuarioIdAndChave(Long usuarioId, String chave);
  List<ProdutoPergunta> findTop50ByProdutoIdAndEstadoOrderByRespondidaEmDesc(Long produtoId, String estado);
  List<ProdutoPergunta> findTop20ByProdutoIdAndUsuarioIdAndEstadoOrderByIdDesc(Long produtoId, Long usuarioId, String estado);
  long countByUsuarioIdAndEstado(Long usuarioId, String estado);
  long countByEstado(String estado);
  List<ProdutoPergunta> findTop100ByUsuarioIdOrderByIdDesc(Long usuarioId);
  List<ProdutoPergunta> findTop100ByEstadoOrderByCriadaEmAsc(String estado);
  List<ProdutoPergunta> findTop50ByEstadoOrderByRespondidaEmDesc(String estado);
}
