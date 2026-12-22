package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.CupomCampanha;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CupomCampanhaRepository extends JpaRepository<CupomCampanha, Long> {
  Optional<CupomCampanha> findByCodigo(String codigo);

  boolean existsByCodigo(String codigo);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from CupomCampanha c where c.codigo = :codigo")
  Optional<CupomCampanha> findLockedByCodigo(String codigo);

  List<CupomCampanha> findAllByOrderByIdDesc();

  @Query("select c from CupomCampanha c where c.donoId = :dono and c.ativo = true and c.inicioEm <= :agora and c.fimEm > :agora order by c.fimEm, c.id")
  List<CupomCampanha> pessoais(Long dono, java.time.LocalDateTime agora);

  @Query("select c from CupomCampanha c where c.publico = true and c.ativo = true and c.inicioEm <= :agora and c.fimEm > :agora order by c.fimEm, c.id")
  List<CupomCampanha> divulgados(java.time.LocalDateTime agora);
}
