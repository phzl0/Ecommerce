package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.AnexoCliente;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnexoClienteRepository extends JpaRepository<AnexoCliente, Long> {
  List<AnexoCliente> findByUsuarioId(Long usuarioId);
  long countByUsuarioIdAndContextoIsNull(Long usuarioId);
  List<AnexoCliente> findByContextoAndReferenciaIdInOrderById(AnexoCliente.Contexto contexto, Collection<Long> referencias);
  List<AnexoCliente> findTop200ByContextoIsNullAndCriadoEmBefore(LocalDateTime limite);
}
