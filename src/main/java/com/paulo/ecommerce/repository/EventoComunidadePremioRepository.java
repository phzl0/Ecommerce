package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoComunidadePremio;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoComunidadePremioRepository extends JpaRepository<EventoComunidadePremio, Long> {
  boolean existsByEventoIdAndUsuarioIdAndMarco(Long eventoId, Long usuarioId, int marco);
  List<EventoComunidadePremio> findByEventoIdAndUsuarioId(Long eventoId, Long usuarioId);
}
