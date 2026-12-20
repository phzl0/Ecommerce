package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.VipBeneficio;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VipBeneficioRepository extends JpaRepository<VipBeneficio, Long> {
  java.util.List<VipBeneficio> findByAtivoTrueOrderByVipMinimoAscOrdemAscIdAsc();
  java.util.List<VipBeneficio> findAllByOrderByVipMinimoAscOrdemAscIdAsc();
}
