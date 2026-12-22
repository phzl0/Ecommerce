package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.GamificacaoAjuste;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface GamificacaoAjusteRepository extends JpaRepository<GamificacaoAjuste, Long> {
  List<GamificacaoAjuste> findTop20ByUsuarioIdOrderByCriadoEmDesc(Long usuarioId);

  List<GamificacaoAjuste> findTop300ByUsuarioIdAndTipoAndCriadoEmBetweenOrderByCriadoEmDesc(
      Long usuarioId, GamificacaoAjuste.Tipo tipo, java.time.LocalDateTime de, java.time.LocalDateTime ate);
  List<GamificacaoAjuste> findTop10ByUsuarioIdAndTemporadaIdAndTipoOrderByCriadoEmDesc(
      Long usuarioId, Long temporadaId, GamificacaoAjuste.Tipo tipo);

  @Query("select coalesce(sum(a.quantidade), 0) from GamificacaoAjuste a where a.usuarioId = ?1 and a.temporadaId = ?2"
      + " and a.tipo = com.paulo.ecommerce.model.GamificacaoAjuste.Tipo.XP")
  long somaXp(Long usuarioId, Long temporadaId);
}
