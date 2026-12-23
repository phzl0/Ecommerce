package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.VendedorRepasse;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendedorRepasseRepository extends JpaRepository<VendedorRepasse, Long> {
  List<VendedorRepasse> findTop50ByVendedorIdOrderByIdDesc(Long vendedorId);
  List<VendedorRepasse> findTop100ByOrderByIdDesc();
}
