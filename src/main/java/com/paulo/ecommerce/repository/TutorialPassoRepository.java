package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.TutorialPasso;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TutorialPassoRepository extends JpaRepository<TutorialPasso, String> {
  List<TutorialPasso> findAllByOrderByOrdemAsc();
}
