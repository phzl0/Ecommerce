package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoGrupo;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoGrupoRepository extends JpaRepository<EventoGrupo, Long> {
  Optional<EventoGrupo> findByCodigo(String codigo);
  boolean existsByCodigo(String codigo);
  /** Grupos abertos do evento, do mais antigo para o mais novo (quem pede um grupo entra no primeiro com vaga). */
  List<EventoGrupo> findByEventoIdAndAbertoTrueOrderByCriadoEmAscIdAsc(Long eventoId);
  List<EventoGrupo> findByEventoId(Long eventoId);
  long countByEventoId(Long eventoId);
}
