package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.ConfirmacaoEmail;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfirmacaoEmailRepository extends JpaRepository<ConfirmacaoEmail, Long> {
  Optional<ConfirmacaoEmail> findByHash(String hash);
}
