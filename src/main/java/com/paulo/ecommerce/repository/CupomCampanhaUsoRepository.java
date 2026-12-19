package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.CupomCampanhaUso;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface CupomCampanhaUsoRepository extends JpaRepository<CupomCampanhaUso, Long> {
  java.util.Optional<CupomCampanhaUso> findByPedidoId(Long pedidoId);

  /** Usos que contam para os limites: pedidos que não foram cancelados. */
  @Query("select count(u) from CupomCampanhaUso u, Pedido p where p.id = u.pedidoId and u.cupomId = :cupomId"
      + " and p.status <> com.paulo.ecommerce.model.Pedido.Status.CANCELADO")
  long usosValidos(Long cupomId);

  @Query("select count(u) from CupomCampanhaUso u, Pedido p where p.id = u.pedidoId and u.cupomId = :cupomId"
      + " and u.usuarioId = :usuarioId and p.status <> com.paulo.ecommerce.model.Pedido.Status.CANCELADO")
  long usosValidosDoCliente(Long cupomId, Long usuarioId);

  /** Por cupom: usos válidos e desconto concedido (pedidos não cancelados). */
  @Query("select u.cupomId, count(u), coalesce(sum(u.desconto), 0) from CupomCampanhaUso u, Pedido p"
      + " where p.id = u.pedidoId and p.status <> com.paulo.ecommerce.model.Pedido.Status.CANCELADO"
      + " group by u.cupomId")
  List<Object[]> resumo();
}
