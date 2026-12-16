package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EventoResgate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventoResgateRepository extends JpaRepository<EventoResgate, Long> {
  boolean existsByEventoIdAndUsuarioId(Long eventoId, Long usuarioId);
  List<EventoResgate> findByUsuarioIdOrderByResgatadoEmDesc(Long usuarioId);

  @org.springframework.data.jpa.repository.Query("select distinct r.usuarioId from EventoResgate r where r.resgatadoEm >= :inicio and r.resgatadoEm < :fim")
  List<Long> usuariosQueResgataram(@org.springframework.data.repository.query.Param("inicio") java.time.LocalDateTime inicio, @org.springframework.data.repository.query.Param("fim") java.time.LocalDateTime fim);
}
