package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.*;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasseEventoRepository extends JpaRepository<PasseEvento, Long> {
  boolean existsByUsuarioIdAndDiaAndAcaoAndReferencia(
      Long usuarioId, LocalDate dia, PasseAcaoTipo acao, String referencia);

  /** Visualizações de produto (usuário, "produto-ID") registradas no período. */
  @org.springframework.data.jpa.repository.Query("select e.usuarioId, e.referencia from PasseEvento e where e.acao = com.paulo.ecommerce.model.PasseAcaoTipo.VIEW_PRODUCT"
      + " and e.dia >= :inicio and e.dia <= :fim")
  java.util.List<Object[]> visualizacoes(@org.springframework.data.repository.query.Param("inicio") LocalDate inicio, @org.springframework.data.repository.query.Param("fim") LocalDate fim);

  @org.springframework.data.jpa.repository.Query("select distinct e.usuarioId from PasseEvento e where e.dia >= :inicio and e.dia <= :fim")
  java.util.List<Long> usuariosAtivos(@org.springframework.data.repository.query.Param("inicio") LocalDate inicio, @org.springframework.data.repository.query.Param("fim") LocalDate fim);
}
