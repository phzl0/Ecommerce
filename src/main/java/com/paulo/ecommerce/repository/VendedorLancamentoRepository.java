package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.VendedorLancamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface VendedorLancamentoRepository extends JpaRepository<VendedorLancamento, Long> {
  List<VendedorLancamento> findByPedidoIdAndTipo(Long pedidoId, VendedorLancamento.Tipo tipo);
  boolean existsByItemPedidoIdAndTipo(Long itemPedidoId, VendedorLancamento.Tipo tipo);
  List<VendedorLancamento> findTop200ByVendedorIdOrderByIdDesc(Long vendedorId);
  List<VendedorLancamento> findByVendedorIdAndRepasseIdIsNullAndLiberarEmLessThanEqual(Long vendedorId, LocalDate hoje);

  @Query("select coalesce(sum(l.liquido), 0) from VendedorLancamento l where l.vendedorId = :vendedorId and l.repasseId is null and l.liberarEm <= :hoje")
  BigDecimal disponivel(Long vendedorId, LocalDate hoje);

  @Query("select coalesce(sum(l.liquido), 0) from VendedorLancamento l where l.vendedorId = :vendedorId and l.repasseId is null and l.liberarEm > :hoje")
  BigDecimal aLiberar(Long vendedorId, LocalDate hoje);

  @Query("select distinct l.vendedorId from VendedorLancamento l where l.repasseId is null")
  List<Long> comSaldoAberto();

  @Query("select coalesce(sum(l.liquido), 0) from VendedorLancamento l where l.itemPedidoId = :itemId")
  BigDecimal liquidoDoItem(Long itemId);
}
