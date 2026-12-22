package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.AvaliacaoVoto;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AvaliacaoVotoRepository extends JpaRepository<AvaliacaoVoto, Long> {
  Optional<AvaliacaoVoto> findByAvaliacaoIdAndUsuarioId(Long avaliacaoId, Long usuarioId);

  long countByAvaliacaoId(Long avaliacaoId);

  @org.springframework.data.jpa.repository.Modifying
  @Query("delete from AvaliacaoVoto v where v.avaliacaoId = :avaliacaoId")
  void apagarDaAvaliacao(Long avaliacaoId);

  /** [avaliação, votos]. Sem voto = ausente. */
  @Query("select v.avaliacaoId, count(v) from AvaliacaoVoto v where v.avaliacaoId in :avaliacoes group by v.avaliacaoId")
  List<Object[]> contar(Collection<Long> avaliacoes);

  @Query("select v.avaliacaoId from AvaliacaoVoto v where v.usuarioId = :usuario and v.avaliacaoId in :avaliacoes")
  Set<Long> votadas(Long usuario, Collection<Long> avaliacoes);
}
