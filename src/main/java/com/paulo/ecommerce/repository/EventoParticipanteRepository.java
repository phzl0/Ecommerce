package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoParticipante;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoParticipanteRepository extends JpaRepository<EventoParticipante, Long> {
  Optional<EventoParticipante> findByEventoIdAndUsuarioId(Long eventoId, Long usuarioId);
  List<EventoParticipante> findByEventoId(Long eventoId);
  List<EventoParticipante> findByGrupoIdOrderByEntrouEmAsc(Long grupoId);
  long countByGrupoId(Long grupoId);
  long countByEventoId(Long eventoId);
}
