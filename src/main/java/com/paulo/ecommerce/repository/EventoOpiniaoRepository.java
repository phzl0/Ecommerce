package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoOpiniao;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventoOpiniaoRepository extends JpaRepository<EventoOpiniao, Long> {
  Optional<EventoOpiniao> findByEventoIdAndUsuarioId(Long eventoId, Long usuarioId);
  List<EventoOpiniao> findByUsuarioIdAndEventoIdIn(Long usuarioId, Collection<Long> eventos);
  List<EventoOpiniao> findByEventoIdOrderByAtualizadoEmDesc(Long eventoId);
  List<EventoOpiniao> findByEventoIdAndComentarioIsNotNullAndOcultaFalse(Long eventoId);

  /** Por evento: comentários visíveis (para o "Comentários (N)" do cartão). */
  @Query("select o.eventoId, count(o) from EventoOpiniao o where o.eventoId in :eventos and o.comentario is not null "
      + "and o.oculta = false group by o.eventoId")
  List<Object[]> comentarios(@Param("eventos") Collection<Long> eventos);

  /** Por evento: curtidas, número de avaliações e soma das notas (uma consulta para a lista toda). */
  @Query("select o.eventoId, sum(case when o.curtiu = true then 1 else 0 end), count(o.nota), coalesce(sum(o.nota), 0) "
      + "from EventoOpiniao o where o.eventoId in :eventos group by o.eventoId")
  List<Object[]> resumo(@Param("eventos") Collection<Long> eventos);
}
