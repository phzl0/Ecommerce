package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EmailTroca;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmailTrocaRepository extends JpaRepository<EmailTroca, Long> {
  Optional<EmailTroca> findByTokenHash(String tokenHash);

  List<EmailTroca> findByUsuarioIdAndUsadoEmIsNull(Long usuarioId);

  long countByUsuarioIdAndCriadoEmAfter(Long usuarioId, LocalDateTime desde);
}
