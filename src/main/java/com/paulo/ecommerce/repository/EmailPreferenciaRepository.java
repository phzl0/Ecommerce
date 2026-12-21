package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.EmailPreferencia;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface EmailPreferenciaRepository extends JpaRepository<EmailPreferencia, Long> {
  List<EmailPreferencia> findByUsuarioId(Long usuarioId);

  @Modifying
  @Query("delete from EmailPreferencia p where p.usuarioId = :usuario and p.tipo in :tipos")
  void ligar(Long usuario, java.util.Collection<String> tipos);

  @Query("select count(p) > 0 from EmailPreferencia p, Usuario u where u.id = p.usuarioId and lower(u.email) = lower(:email) and p.tipo = :tipo")
  boolean desligado(String email, String tipo);
}
