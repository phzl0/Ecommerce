package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.ContaEvento;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ContaEventoRepository extends JpaRepository<ContaEvento, Long> {
  List<ContaEvento> findTop30ByUsuarioIdOrderByCriadoEmDescIdDesc(Long usuarioId);

  boolean existsByUsuarioIdAndTipoIn(Long usuarioId, Collection<ContaEvento.Tipo> tipos);

  boolean existsByUsuarioIdAndTipoInAndAparelhoHash(Long usuarioId, Collection<ContaEvento.Tipo> tipos, String aparelhoHash);

  Optional<ContaEvento> findFirstByUsuarioIdAndSessaoHashAndTipoInOrderByCriadoEmDesc(
      Long usuarioId, String sessaoHash, Collection<ContaEvento.Tipo> tipos);

  @Modifying
  @Query("delete from ContaEvento e where e.criadoEm < :limite")
  int apagarAntesDe(LocalDateTime limite);
}
