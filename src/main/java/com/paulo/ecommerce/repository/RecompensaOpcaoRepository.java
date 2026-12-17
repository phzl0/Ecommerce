package com.paulo.ecommerce.repository;
import com.paulo.ecommerce.model.RecompensaOpcao;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RecompensaOpcaoRepository extends JpaRepository<RecompensaOpcao, Long> {
  java.util.List<RecompensaOpcao> findByRecompensaIdOrderByIdAsc(Long recompensaId);
  @org.springframework.data.jpa.repository.Query("select o from RecompensaOpcao o join fetch o.produto where o.recompensa.id in :ids order by o.id")
  java.util.List<RecompensaOpcao> findByRecompensaIdInOrderByIdAsc(java.util.Collection<Long> ids);
}
