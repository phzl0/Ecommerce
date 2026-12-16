package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.SacolaItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SacolaItemRepository extends JpaRepository<SacolaItem, Long> {
  List<SacolaItem> findByUsuarioIdOrderById(Long usuarioId);
}
