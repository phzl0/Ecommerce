package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Notificacao;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {
  List<Notificacao> findTop30ByUsuarioIdOrderByIdDesc(Long usuarioId);
  long countByUsuarioIdAndLidaFalse(Long usuarioId);

  /** {@code antes} = id da última já mostrada. */
  @Query("select n from Notificacao n where n.usuarioId = :usuarioId and n.id < :antes and n.tipo in :tipos order by n.id desc")
  List<Notificacao> pagina(Long usuarioId, Collection<Notificacao.Tipo> tipos, Long antes, Pageable limite);

  Optional<Notificacao> findByIdAndUsuarioId(Long id, Long usuarioId);

  /** Um anúncio vira uma mensagem no Correio de cada conta ativa, numa só instrução. */
  @Modifying
  @Query(nativeQuery = true, value = "insert into notificacoes (usuario_id, titulo, mensagem, detalhe, destino, criado_em, lida, tipo, anuncio_id)"
      + " select u.id, :titulo, :resumo, :texto, :destino, :agora, false, 'ANUNCIO', :anuncioId from usuarios u where u.bloqueado = false")
  int entregarAnuncio(Long anuncioId, String titulo, String resumo, String texto, String destino, LocalDateTime agora);

  @Modifying
  @Query("delete from Notificacao n where n.anuncioId = :anuncioId")
  void retirarAnuncio(Long anuncioId);

  @Modifying
  @Query("update Notificacao n set n.lida = true where n.usuarioId = :usuarioId and n.lida = false and n.id <= :ate")
  void marcarLidas(Long usuarioId, Long ate);
}
