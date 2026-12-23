package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.ItemPedido;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ItemPedidoRepository extends JpaRepository<ItemPedido, Long> {
  /** Marketplace: itens vendidos por um vendedor em pedidos pagos (os mais novos primeiro). */
  @Query("""
      select i from ItemPedido i join fetch i.pedido p left join p.pagamento pg
      where i.vendedor.id = :vendedorId and p.status in ('CONFIRMADO','ENVIADO','ENTREGUE')
        and (pg.status = 'APROVADO' or p.recompensa = true)
      order by p.dataPedido desc, i.id
      """)
  List<ItemPedido> vendidosPor(Long vendedorId);

  @Query("select i from ItemPedido i where i.pedido.id = :pedidoId and i.vendedor.id = :vendedorId")
  List<ItemPedido> doVendedorNoPedido(Long pedidoId, Long vendedorId);

  List<ItemPedido> findByPedidoIdOrderByIdAsc(Long pedidoId);

  @Query("select distinct i.pedido.id from ItemPedido i where i.vendedor.id = :vendedorId")
  List<Long> pedidosDoVendedor(Long vendedorId);

  /** Reputação: unidades entregues e pedidos entregues do vendedor. */
  @Query("select coalesce(sum(i.quantidade), 0) from ItemPedido i where i.vendedor.id = :vendedorId and i.pedido.status = 'ENTREGUE'")
  long unidadesEntregues(Long vendedorId);

  @Query("select count(distinct i.pedido.id) from ItemPedido i where i.vendedor.id = :vendedorId and i.pedido.status in ('ENTREGUE','CANCELADO')")
  long pedidosConcluidos(Long vendedorId);

  @Query("select count(distinct i.pedido.id) from ItemPedido i where i.vendedor.id = :vendedorId and i.pedido.status = 'CANCELADO' and exists (select pg.id from Pagamento pg where pg.pedido = i.pedido and pg.status in ('APROVADO','REEMBOLSADO'))")
  long pedidosCanceladosDepoisDePagos(Long vendedorId);
}
