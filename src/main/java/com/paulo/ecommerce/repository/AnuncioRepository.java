package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Anuncio;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnuncioRepository extends JpaRepository<Anuncio, Long> {
  List<Anuncio> findTop50ByOrderByIdDesc();
}
