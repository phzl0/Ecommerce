package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.PedidoReclamacao;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoReclamacaoRepository extends JpaRepository<PedidoReclamacao, Long> {
  Optional<PedidoReclamacao> findByPedidoIdAndChave(Long pedidoId, String chave);
  Optional<PedidoReclamacao> findFirstByPedidoIdAndEstado(Long pedidoId, String estado);
  List<PedidoReclamacao> findByPedidoIdOrderByIdDesc(Long pedidoId);
  @org.springframework.data.jpa.repository.Query("select distinct r.pedidoId from PedidoReclamacao r where r.pedidoId in :ids")
  List<Long> pedidosComReclamacao(java.util.Collection<Long> ids);
  long countByEstado(String estado);
  List<PedidoReclamacao> findByPedidoIdInOrderByIdDesc(java.util.Collection<Long> pedidos);
  List<PedidoReclamacao> findTop100ByEstadoOrderByResponderAteAsc(String estado);
  List<PedidoReclamacao> findTop100ByEstadoAndResponderAteBeforeOrderByResponderAteAsc(String estado, LocalDateTime limite);
}
