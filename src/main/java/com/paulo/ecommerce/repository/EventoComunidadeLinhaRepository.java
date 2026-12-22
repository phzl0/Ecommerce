package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoComunidadeLinha;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoComunidadeLinhaRepository extends JpaRepository<EventoComunidadeLinha, EventoComunidadeLinha.Chave> {
  List<EventoComunidadeLinha> findByEventoIdOrderByMarcoAsc(Long eventoId);
}
