package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.PagamentoDivergencia;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PagamentoDivergenciaRepository extends JpaRepository<PagamentoDivergencia, Long> {
  Optional<PagamentoDivergencia> findByMpPaymentId(String mpPaymentId);

  List<PagamentoDivergencia> findTop50ByResolvidaFalseOrderByUltimaOcorrenciaEmDesc();

  long countByResolvidaFalse();
}
