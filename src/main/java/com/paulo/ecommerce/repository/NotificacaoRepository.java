package com.paulo.ecommerce.repository;

import com.paulo.ecommerce.model.Notificacao;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;

public interface NotificacaoRepository extends JpaRepository<Notificacao, Long> {
  /** Sino: só o que o cliente não tirou dele. */
  List<Notificacao> findTop30ByUsuarioIdAndOcultaSinoFalseOrderByIdDesc(Long usuarioId);
  long countByUsuarioIdAndLidaFalseAndOcultaSinoFalse(Long usuarioId);
  long countByUsuarioIdAndLidaFalse(Long usuarioId);
  List<Notificacao> findTop30ByUsuarioIdOrderByIdDesc(Long usuarioId);
  Optional<Notificacao> findTopByUsuarioIdOrderByIdDesc(Long usuarioId);

  /** Correio. {@code antes} = id da última já mostrada. */
  @Query("select n from Notificacao n where n.usuarioId = :usuarioId and n.id < :antes and n.tipo in :tipos"
      + " and (:soNaoLidas = false or n.lida = false) order by n.id desc")
  List<Notificacao> pagina(Long usuarioId, Collection<Notificacao.Tipo> tipos, Long antes, boolean soNaoLidas, Pageable limite);

  @Query("select n.tipo, count(n) from Notificacao n where n.usuarioId = :usuarioId and n.lida = false group by n.tipo")
  List<Object[]> naoLidasPorTipo(Long usuarioId);

  /** Ações em grupo: sempre presas à conta, então ids de outra pessoa são ignorados. */
  @Modifying
  @Query("update Notificacao n set n.lida = :lida where n.usuarioId = :usuarioId and n.id in :ids")
  int marcar(Long usuarioId, Collection<Long> ids, boolean lida);

  @Modifying
  @Query("update Notificacao n set n.ocultaSino = true where n.usuarioId = :usuarioId and n.id in :ids")
  int ocultarDoSino(Long usuarioId, Collection<Long> ids);

  @Modifying
  @Query("delete from Notificacao n where n.usuarioId = :usuarioId and n.id in :ids")
  int excluir(Long usuarioId, Collection<Long> ids);

  Optional<Notificacao> findByIdAndUsuarioId(Long id, Long usuarioId);

  /** Um anúncio vira uma mensagem no Correio de cada conta ativa, numa só instrução. */
  @Modifying
  @Query(nativeQuery = true, value = "insert into notificacoes (usuario_id, titulo, mensagem, detalhe, destino, criado_em, lida, oculta_sino, tipo, anuncio_id)"
      + " select u.id, :titulo, :resumo, :texto, :destino, :agora, false, false, 'ANUNCIO', :anuncioId from usuarios u where u.bloqueado = false")
  int entregarAnuncio(Long anuncioId, String titulo, String resumo, String texto, String destino, LocalDateTime agora);

  @Modifying
  @Query("delete from Notificacao n where n.anuncioId = :anuncioId")
  void retirarAnuncio(Long anuncioId);

  @Modifying
  @Query("update Notificacao n set n.lida = true where n.usuarioId = :usuarioId and n.lida = false and n.id <= :ate")
  void marcarLidas(Long usuarioId, Long ate);
}
