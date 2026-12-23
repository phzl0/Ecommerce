package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Pedido;
import com.paulo.ecommerce.model.Pagamento;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface PedidoRepository extends JpaRepository<Pedido, Long> {
  java.util.List<Pedido> findByPedidoOrigemId(Long pedidoOrigemId);

  /** Pedidos físicos entregues na janela [de, ate] que ainda não receberam o lembrete de avaliação. */
  @Query("""
    select p.id from Pedido p, PedidoExpedicao e where e.pedidoId = p.id
    and p.status = com.paulo.ecommerce.model.Pedido.Status.ENTREGUE and p.avaliacaoLembradaEm is null
    and e.entregueEm between :de and :ate order by p.id""")
  List<Long> paraLembreteAvaliacao(LocalDateTime de, LocalDateTime ate, Pageable page);

  /** Pedidos só digitais com todos os códigos liberados, o último na janela [de, ate], sem pedido de avaliação. */
  @Query("""
    select d.pedidoId from DigitalEntrega d, Pedido p where p.id = d.pedidoId
    and p.status = com.paulo.ecommerce.model.Pedido.Status.CONFIRMADO and p.avaliacaoLembradaEm is null
    and not exists (select i.id from ItemPedido i where i.pedido = p and i.tipo = com.paulo.ecommerce.model.Produto.Tipo.FISICO)
    group by d.pedidoId
    having sum(case when d.estado = 'LIBERADO' then 0 else 1 end) = 0 and max(d.liberadoEm) between :de and :ate
    order by d.pedidoId""")
  List<Long> paraAvaliacaoDigital(LocalDateTime de, LocalDateTime ate, Pageable page);

  @EntityGraph(attributePaths={"usuario","pagamento"})
  @Query("""
    select p from Pedido p left join PedidoExpedicao e on e.pedidoId=p.id left join p.pagamento pg
    where p.status in ('CONFIRMADO','ENVIADO','ENTREGUE') and p.temporadaPasseId is null
    and (p.recompensa=true or p.pedidoOrigemId is not null or pg.status='APROVADO')
    and exists(select i.id from ItemPedido i where i.pedido=p and i.tipo='FISICO' and i.envioPor='LEVEL')
    and (:etapa='' or coalesce(e.etapa,'NA_FILA')=:etapa)
    """)
  Page<Pedido> filaExpedicao(String etapa,Pageable pagina);

  /** Pedidos físicos liberados para envio que ainda não saíram (para o alerta de postagem). */
  @EntityGraph(attributePaths={"usuario","pagamento"})
  @Query("""
    select p from Pedido p left join PedidoExpedicao e on e.pedidoId=p.id left join p.pagamento pg
    where p.status='CONFIRMADO' and p.temporadaPasseId is null
    and (p.recompensa=true or p.pedidoOrigemId is not null or pg.status='APROVADO')
    and exists(select i.id from ItemPedido i where i.pedido=p and i.tipo='FISICO')
    and coalesce(e.etapa,'NA_FILA') not in ('ENVIADO','ENTREGUE')
    and p.cancelamentoSolicitadoEm is null
    order by p.dataPedido asc
    """)
  java.util.List<Pedido> aguardandoEnvio(Pageable limite);

  /** Pagos com cancelamento pedido pelo cliente, ainda não cancelados (reembolso a confirmar). */
  java.util.List<Pedido> findTop100ByCancelamentoSolicitadoEmIsNotNullAndStatusNotOrderByCancelamentoSolicitadoEmAsc(Pedido.Status status);

  java.util.Optional<Pedido> findByUsuarioIdAndCheckoutKey(Long usuarioId, String checkoutKey);

  java.util.Optional<Pedido> findFirstByUsuarioIdAndPasseMensalTrueAndStatusAndDataPedidoAfterOrderByIdDesc(
      Long usuarioId, Pedido.Status status, LocalDateTime limite);

  @Query("""
      select p from Pedido p join fetch p.pagamento pg
      where p.usuario.id = :usuarioId and p.temporadaPasseId is not null
        and p.status <> 'CANCELADO' and pg.status = 'APROVADO'
        and p.temporadaPasseId = :temporadaId and pg.pagoEm >= :limite
      """)
  List<Pedido> pagamentosPasse(Long usuarioId, Long temporadaId, LocalDateTime limite);

  List<Pedido> findTop100ByStatusAndDataPedidoBeforeOrderByIdAsc(
      Pedido.Status status, LocalDateTime limite);

  @Query("""
      select p.subtotal - p.desconto from Pedido p join p.pagamento pg
      where p.usuario.id = :usuario and p.temporadaPasseId is null
        and p.status <> 'CANCELADO' and pg.status = 'APROVADO'
        and pg.pagoEm >= :inicio and pg.pagoEm < :fim
        and p.subtotal - p.desconto >= :minimo
      """)
  List<BigDecimal> comprasEvento(Long usuario, LocalDateTime inicio, LocalDateTime fim, BigDecimal minimo);

  @Query("select p.usuario.email from Pedido p where p.id = :id")
  java.util.Optional<String> findOwnerEmail(@Param("id") Long id);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select x from Pedido x where x.id = :value")
  java.util.Optional<Pedido> findLockedById(
      @org.springframework.data.repository.query.Param("value") Long value);

  @EntityGraph(attributePaths = {"usuario", "itens", "itens.produto"})
  List<Pedido> findByUsuarioIdOrderByDataPedidoDesc(Long usuarioId);

  @EntityGraph(attributePaths = {"usuario", "itens", "itens.produto"})
  List<Pedido> findAll(Sort sort);

  @Query(
      """
        SELECT COALESCE(SUM(p.total), 0)
        FROM Pedido p
        WHERE p.status != 'CANCELADO' AND p.pagamento.status = 'APROVADO'
        AND p.dataPedido >= :inicio
        """)
  BigDecimal receitaDesde(@Param("inicio") LocalDateTime inicio);

  @Query(
      """
        SELECT p FROM Pedido p
        LEFT JOIN FETCH p.usuario
        LEFT JOIN FETCH p.pagamento
        LEFT JOIN FETCH p.itens i
        LEFT JOIN FETCH i.produto
        WHERE p.id = :id
        """)
  java.util.Optional<Pedido> findByIdComDetalhes(@Param("id") Long id);

  @Query("SELECT COUNT(p) FROM Pedido p WHERE p.status = :status")
  long countByStatus(@Param("status") Pedido.Status status);

  @Query("select count(p) from Pedido p where p.status=:status and p.temporadaPasseId is null and exists (select i.id from ItemPedido i where i.pedido=p and i.tipo='FISICO')")
  long countByStatusAndTemporadaPasseIdIsNull(Pedido.Status status);

  @EntityGraph(attributePaths = {"usuario", "pagamento"})
  @Query("""
      select p from Pedido p left join p.pagamento pg
      where (:status is null or p.status = :status)
        and (:pagamento is null or pg.status = :pagamento)
        and (:envio = false or (p.temporadaPasseId is null and exists (select i.id from ItemPedido i where i.pedido=p and i.tipo='FISICO')))
        and (:busca = '' or locate(lower(:busca), lower(coalesce(p.numero, ''))) > 0
          or locate(lower(:busca), lower(p.usuario.nome)) > 0
          or locate(lower(:busca), lower(p.usuario.email)) > 0
          or str(p.id) = :busca)
      """)
  Page<Pedido> buscarPedidosAdmin(Pedido.Status status, Pagamento.StatusPagamento pagamento,
      String busca, boolean envio, Pageable pagina);

  @Query(
      """
        SELECT p FROM Pedido p
        LEFT JOIN FETCH p.usuario
        WHERE p.dataPedido >= :inicio
        ORDER BY p.dataPedido DESC, p.id DESC
        """)
  List<Pedido> findPedidosRecentes(@Param("inicio") LocalDateTime inicio, Pageable pagina);

  /** Por cliente: total de pedidos, valor pago (pedidos confirmados em diante) e último pedido. */
  @Query(
      """
        SELECT p.usuario.id, COUNT(p),
          COALESCE(SUM(CASE WHEN p.status IN (com.paulo.ecommerce.model.Pedido.Status.CONFIRMADO,
            com.paulo.ecommerce.model.Pedido.Status.ENVIADO, com.paulo.ecommerce.model.Pedido.Status.ENTREGUE)
            THEN p.total ELSE 0 END), 0),
          MAX(p.dataPedido)
        FROM Pedido p WHERE p.usuario.id IN :usuarios GROUP BY p.usuario.id
        """)
  List<Object[]> resumoPorCliente(@Param("usuarios") java.util.Collection<Long> usuarios);

  /** Compras anteriores que não foram canceladas (ignora recompensas, trocas e o próprio pedido). */
  @Query(
      """
        SELECT COUNT(p) FROM Pedido p WHERE p.usuario.id = :usuarioId
          AND p.status <> com.paulo.ecommerce.model.Pedido.Status.CANCELADO
          AND p.recompensa = false AND p.pedidoOrigemId IS NULL AND p.id <> :exceto
        """)
  long comprasAnteriores(@Param("usuarioId") Long usuarioId, @Param("exceto") Long exceto);

  /** Pedidos do período com cliente, itens e pagamento (relatórios; período limitado pelo serviço). */
  @Query(
      """
        SELECT DISTINCT p FROM Pedido p
        LEFT JOIN FETCH p.usuario
        LEFT JOIN FETCH p.itens
        WHERE p.dataPedido >= :inicio AND p.dataPedido < :fim
        ORDER BY p.dataPedido ASC
        """)
  List<Pedido> doPeriodo(@Param("inicio") LocalDateTime inicio, @Param("fim") LocalDateTime fim);

  /** Compras aprovadas no período (Missão da Comunidade): sem prêmio, troca, Premium ou pedido cancelado; um
   *  reembolso total tira a compra da conta. Com usuários, só as deles (meta do grupo). */
  @org.springframework.data.jpa.repository.Query("select count(p) from Pedido p where p.pagamento.status = "
      + "com.paulo.ecommerce.model.Pagamento$StatusPagamento.APROVADO and p.pagamento.pagoEm >= :inicio "
      + "and p.pagamento.pagoEm < :fim and p.status <> com.paulo.ecommerce.model.Pedido$Status.CANCELADO "
      + "and p.recompensa = false and p.pedidoOrigemId is null and p.temporadaPasseId is null")
  long comprasAprovadasEntre(@org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio,
      @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);

  /** Mesmas compras, por cliente: [id da conta, número de compras]. Quem aparece aqui participa da missão. */
  @org.springframework.data.jpa.repository.Query("select p.usuario.id, count(p) from Pedido p where p.pagamento.status = "
      + "com.paulo.ecommerce.model.Pagamento$StatusPagamento.APROVADO and p.pagamento.pagoEm >= :inicio "
      + "and p.pagamento.pagoEm < :fim and p.status <> com.paulo.ecommerce.model.Pedido$Status.CANCELADO "
      + "and p.recompensa = false and p.pedidoOrigemId is null and p.temporadaPasseId is null group by p.usuario.id")
  java.util.List<Object[]> comprasPorClienteEntre(@org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio,
      @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);

  @org.springframework.data.jpa.repository.Query("select count(p) from Pedido p where p.usuario.id in :usuarios "
      + "and p.pagamento.status = com.paulo.ecommerce.model.Pagamento$StatusPagamento.APROVADO and p.pagamento.pagoEm >= :inicio "
      + "and p.pagamento.pagoEm < :fim and p.status <> com.paulo.ecommerce.model.Pedido$Status.CANCELADO "
      + "and p.recompensa = false and p.pedidoOrigemId is null and p.temporadaPasseId is null")
  long comprasAprovadasEntre(@org.springframework.data.repository.query.Param("usuarios") java.util.Collection<Long> usuarios,
      @org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio,
      @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);
}
