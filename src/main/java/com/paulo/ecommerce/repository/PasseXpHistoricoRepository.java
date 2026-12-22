package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.PasseOrigemXpTipo;
import com.paulo.ecommerce.model.PasseXpHistorico;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasseXpHistoricoRepository extends JpaRepository<PasseXpHistorico, Long> {
  List<PasseXpHistorico> findByUsuarioIdAndTemporadaId(Long usuarioId, Long temporadaId);

  List<PasseXpHistorico> findByUsuarioIdAndOrigemTipoAndReferencia(
      Long usuarioId, PasseOrigemXpTipo origemTipo, String referencia);

  Optional<PasseXpHistorico> findByUsuarioIdAndTemporadaIdAndOrigemTipoAndReferencia(
      Long usuarioId, Long temporadaId, PasseOrigemXpTipo origemTipo, String referencia);

  List<PasseXpHistorico> findTop300ByUsuarioIdAndCriadoEmBetweenOrderByCriadoEmDesc(
      Long usuarioId, java.time.LocalDateTime de, java.time.LocalDateTime ate);
  List<PasseXpHistorico> findTop10ByUsuarioIdAndTemporadaIdOrderByCriadoEmDesc(
      Long usuarioId, Long temporadaId);

  /** XP de missões (ações gratuitas) dos clientes: usuário, temporada (curva de XP), id da temporada, ganho, estorno, data. */
  @org.springframework.data.jpa.repository.Query("select h.usuario.id, h.temporada, h.temporada.id, h.xpGanho, h.xpEstornado, h.estornado, h.criadoEm"
      + " from PasseXpHistorico h where h.origemTipo = com.paulo.ecommerce.model.PasseOrigemXpTipo.MISSION"
      + " and h.usuario.id in :ids")
  List<Object[]> xpGratuito(@org.springframework.data.repository.query.Param("ids") java.util.Collection<Long> ids);

  @org.springframework.data.jpa.repository.Query("select distinct h.usuario.id from PasseXpHistorico h where h.criadoEm >= :inicio and h.criadoEm < :fim")
  List<Long> usuariosComXp(@org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio, @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);
}
