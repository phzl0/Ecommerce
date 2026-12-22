package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EnderecoEntrega;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EnderecoEntregaRepository extends JpaRepository<EnderecoEntrega, Long> {
  List<EnderecoEntrega> findByUsuarioIdOrderByPrincipalDescIdDesc(Long usuarioId);
  Optional<EnderecoEntrega> findByUsuarioIdAndPrincipalTrue(Long usuarioId);
  Optional<EnderecoEntrega> findByIdAndUsuarioId(Long id, Long usuarioId);
  long countByUsuarioId(Long usuarioId);

  /** Antes de marcar outro: o banco só aceita um principal por cliente. */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query("update EnderecoEntrega e set e.principal = false where e.usuarioId = :usuarioId and e.principal = true")
  void desmarcarPrincipal(Long usuarioId);
}
