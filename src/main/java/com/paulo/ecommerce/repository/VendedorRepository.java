package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Vendedor;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VendedorRepository extends JpaRepository<Vendedor, Long> {
  Optional<Vendedor> findByUsuarioEmail(String email);
  Optional<Vendedor> findBySlug(String slug);
  boolean existsByCnpjIndice(String cnpjIndice);
  boolean existsBySlug(String slug);
  List<Vendedor> findAllByOrderByCriadoEmDesc();
  List<Vendedor> findByStatusOrderByCriadoEmAsc(Vendedor.Status status);
  long countByStatus(Vendedor.Status status);
}
