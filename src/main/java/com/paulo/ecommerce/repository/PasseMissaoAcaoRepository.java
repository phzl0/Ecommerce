package com.paulo.ecommerce.repository;
import com.paulo.ecommerce.model.PasseMissaoAcao;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PasseMissaoAcaoRepository extends JpaRepository<PasseMissaoAcao,Long>{
 /** Já contou alguma vez esta referência (ex.: "review-12")? */
 boolean existsByUsuarioIdAndReferencia(Long usuario,String referencia);
 boolean existsByUsuarioIdAndTemplateIdAndPeriodoInicioAndReferencia(Long usuario,Long template,java.time.LocalDateTime inicio,String referencia);
}
