package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoSemanal;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoSemanalRepository extends JpaRepository<EventoSemanal, Long> {
  List<EventoSemanal> findTop30ByOrderByInicioDesc();
  boolean existsByTipoAndInicio(com.paulo.ecommerce.model.TipoEvento tipo, LocalDateTime inicio);
  java.util.Optional<EventoSemanal> findFirstByTipoAndInicio(com.paulo.ecommerce.model.TipoEvento tipo, java.time.LocalDateTime inicio);

  /** Eventos que cruzam o período [inicio, fim) (calendário do admin). */
  List<EventoSemanal> findByInicioLessThanAndFimGreaterThanOrderByInicioAsc(LocalDateTime fim, LocalDateTime inicio);
  long countByInicioLessThanEqualAndFimGreaterThan(LocalDateTime inicio, LocalDateTime fim);
  List<EventoSemanal> findByInicioLessThanEqualAndFimGreaterThan(LocalDateTime inicio, LocalDateTime fim);
  java.util.Optional<EventoSemanal> findFirstByFimGreaterThanAndInicioLessThanOrderByInicioAsc(LocalDateTime agora, LocalDateTime limite);
}
