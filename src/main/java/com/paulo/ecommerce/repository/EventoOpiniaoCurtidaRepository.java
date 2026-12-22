package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoOpiniaoCurtida;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventoOpiniaoCurtidaRepository extends JpaRepository<EventoOpiniaoCurtida, EventoOpiniaoCurtida.Chave> {
  List<EventoOpiniaoCurtida> findByUsuarioIdAndOpiniaoIdIn(Long usuarioId, Collection<Long> opinioes);

  /** Por comentário: número de curtidas (uma consulta para a lista toda). */
  @Query("select c.opiniaoId, count(c) from EventoOpiniaoCurtida c where c.opiniaoId in :opinioes group by c.opiniaoId")
  List<Object[]> contagem(@Param("opinioes") Collection<Long> opinioes);
}
