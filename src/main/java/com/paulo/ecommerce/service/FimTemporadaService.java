package com.paulo.ecommerce.service;

import com.paulo.ecommerce.model.PasseRecompensaNivel;
import com.paulo.ecommerce.model.PasseTemporada;
import com.paulo.ecommerce.repository.PasseProgressoUsuarioRepository;
import com.paulo.ecommerce.repository.PasseRecompensaNivelRepository;
import com.paulo.ecommerce.repository.PasseRecompensaResgateRepository;
import com.paulo.ecommerce.repository.PasseTemporadaRepository;
import com.paulo.ecommerce.repository.RecompensaOpcaoRepository;
import com.paulo.ecommerce.repository.UsuarioRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fim da temporada: recompensas liberadas e não resgatadas vão sozinhas para o Baú do cliente
 * (decisão de 17/12/2026). Cada cliente é processado numa transação própria, com a conta travada; a
 * temporada só é marcada como fechada quando todos deram certo, então uma falha é refeita na próxima
 * rodada sem duplicar nada (um resgate por cliente e recompensa).
 */
@Service
public class FimTemporadaService {
  private static final Logger log = LoggerFactory.getLogger(FimTemporadaService.class);

  private final PasseTemporadaRepository temporadas;
  private final PasseProgressoUsuarioRepository progressos;
  private final PasseRecompensaNivelRepository recompensas;
  private final PasseRecompensaResgateRepository resgates;
  private final RecompensaOpcaoRepository opcoes;
  private final UsuarioRepository usuarios;
  private final PasseService passe;
  private final BauService bau;
  private final NotificacaoService notificacoes;
  private final TransactionTemplate novaTransacao;

  public FimTemporadaService(PasseTemporadaRepository temporadas, PasseProgressoUsuarioRepository progressos,
      PasseRecompensaNivelRepository recompensas, PasseRecompensaResgateRepository resgates,
      RecompensaOpcaoRepository opcoes, UsuarioRepository usuarios, PasseService passe, BauService bau,
      NotificacaoService notificacoes, PlatformTransactionManager transacoes) {
    this.temporadas = temporadas;
    this.progressos = progressos;
    this.recompensas = recompensas;
    this.resgates = resgates;
    this.opcoes = opcoes;
    this.usuarios = usuarios;
    this.passe = passe;
    this.bau = bau;
    this.notificacoes = notificacoes;
    this.novaTransacao = new TransactionTemplate(transacoes);
    this.novaTransacao.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  @Scheduled(fixedDelay = 60 * 60_000, initialDelay = 360_000)
  public void fecharVencidas() {
    for (var temporada : temporadas.findByFimEmBeforeAndBauFechadoEmIsNull(LocalDate.now())) {
      try {
        fechar(temporada.getId());
      } catch (RuntimeException e) {
        log.warn("Fim da temporada {} não concluído; nova tentativa na próxima rodada.", temporada.getId(), e);
      }
    }
  }

  /** Guarda no Baú os prêmios pendentes de uma temporada já encerrada. Devolve quantos guardou. */
  public int fechar(Long temporadaId) {
    var temporada = temporadas.findById(temporadaId).orElseThrow();
    if (temporada.getBauFechadoEm() != null) return 0;
    if (!LocalDate.now().isAfter(temporada.getFimEm()))
      throw new IllegalStateException("A temporada ainda não acabou.");
    int guardados = 0;
    boolean falhou = false;
    for (Long usuarioId : progressos.usuariosComXp(temporadaId, temporada.curva().necessario(1))) {
      try {
        Integer n = novaTransacao.execute(status -> guardar(usuarioId, temporadaId));
        guardados += n == null ? 0 : n;
      } catch (RuntimeException e) {
        falhou = true;
        log.warn("Prêmios da temporada {} não guardados para o cliente {}.", temporadaId, usuarioId, e);
      }
    }
    if (!falhou) novaTransacao.executeWithoutResult(status -> temporadas.findById(temporadaId)
        .ifPresent(t -> t.setBauFechadoEm(LocalDateTime.now())));
    return guardados;
  }

  private int guardar(Long usuarioId, Long temporadaId) {
    var usuario = usuarios.findLockedById(usuarioId).orElseThrow();
    PasseTemporada temporada = temporadas.findById(temporadaId).orElseThrow();
    int xp = progressos.findByUsuarioIdAndTemporadaId(usuarioId, temporadaId)
        .map(p -> p.getXpTotal() == null ? 0 : p.getXpTotal()).orElse(0);
    var jaResgatadas = resgates.findByUsuarioIdAndTemporadaId(usuarioId, temporadaId).stream()
        .map(r -> r.getRecompensa().getId()).collect(Collectors.toSet());
    boolean premium = passe.premiumAteOFim(usuario, temporada);
    List<PasseRecompensaNivel> pendentes = recompensas.findByTemporadaIdOrderByNivelAsc(temporadaId).stream()
        .filter(r -> temporada.curva().necessario(r.getNivel()) <= xp)
        .filter(r -> !jaResgatadas.contains(r.getId()))
        .filter(r -> !r.isPremium() || premium)
        .toList();
    for (var recompensa : pendentes) {
      var resgate = passe.montarResgate(usuario, temporada, recompensa);
      resgate.setAutomatico(true);
      resgates.save(resgate);
      // Prêmio físico com opções: fica no Baú para o cliente escolher; o estoque é reservado na escolha.
      if (!opcoes.findByRecompensaIdOrderByIdAsc(recompensa.getId()).isEmpty())
        bau.guardarParaEscolher(usuarioId, "PASSE-" + recompensa.getId(), recompensa.getTitulo());
    }
    if (!pendentes.isEmpty())
      notificacoes.registrar(usuarioId, "Seus prêmios foram para o Baú",
          (pendentes.size() == 1 ? "1 prêmio liberado" : pendentes.size() + " prêmios liberados")
              + " na temporada " + temporada.getNome()
              + (pendentes.size() == 1 ? " agora está" : " agora estão") + " no seu Baú.", "/conta/beneficios");
    return pendentes.size();
  }
}
