package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoProduto;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EventoProdutoRepository extends JpaRepository<EventoProduto, EventoProduto.Chave> {
  List<EventoProduto> findByEventoIdOrderByOrdemAscProdutoIdAsc(Long eventoId);

  @Modifying
  @Query("delete from EventoProduto p where p.eventoId = :eventoId")
  void apagarDoEvento(Long eventoId);
}
