package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.PedidoPacote;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoPacoteRepository extends JpaRepository<PedidoPacote, Long> {
  List<PedidoPacote> findByPedidoIdOrderByIdAsc(Long pedidoId);
  Optional<PedidoPacote> findByPedidoIdAndVendedorId(Long pedidoId, Long vendedorId);
  long countByVendedorIdAndEtapa(Long vendedorId, PedidoPacote.Etapa etapa);
}
