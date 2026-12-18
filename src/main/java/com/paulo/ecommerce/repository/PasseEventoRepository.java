package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.*;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PasseEventoRepository extends JpaRepository<PasseEvento, Long> {
  boolean existsByUsuarioIdAndDiaAndAcaoAndReferencia(
      Long usuarioId, LocalDate dia, PasseAcaoTipo acao, String referencia);

  /** Ganho único da conta (perfil, e-mail) já registrado alguma vez. */
  boolean existsByUsuarioIdAndAcao(Long usuarioId, PasseAcaoTipo acao);

  boolean existsByUsuarioIdAndAcaoAndDiaBefore(Long usuarioId, PasseAcaoTipo acao, LocalDate dia);

  /** Dias com a ação a partir de uma data, do mais recente para o mais antigo (sequência de check-ins). */
  @org.springframework.data.jpa.repository.Query(
      "select distinct e.dia from PasseEvento e where e.usuarioId = :usuario and e.acao = :acao and e.dia >= :desde order by e.dia desc")
  java.util.List<LocalDate> dias(@org.springframework.data.repository.query.Param("usuario") Long usuarioId,
      @org.springframework.data.repository.query.Param("acao") PasseAcaoTipo acao,
      @org.springframework.data.repository.query.Param("desde") LocalDate desde);

  /** Visualizações de produto (usuário, "produto-ID") registradas no período. */
  @org.springframework.data.jpa.repository.Query("select e.usuarioId, e.referencia from PasseEvento e where e.acao = com.paulo.ecommerce.model.PasseAcaoTipo.VIEW_PRODUCT"
      + " and e.dia >= :inicio and e.dia <= :fim")
  java.util.List<Object[]> visualizacoes(@org.springframework.data.repository.query.Param("inicio") LocalDate inicio, @org.springframework.data.repository.query.Param("fim") LocalDate fim);

  @org.springframework.data.jpa.repository.Query("select distinct e.usuarioId from PasseEvento e where e.dia >= :inicio and e.dia <= :fim")
  java.util.List<Long> usuariosAtivos(@org.springframework.data.repository.query.Param("inicio") LocalDate inicio, @org.springframework.data.repository.query.Param("fim") LocalDate fim);
}
