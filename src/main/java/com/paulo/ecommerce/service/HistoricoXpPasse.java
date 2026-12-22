package com.paulo.ecommerce.service;

import com.paulo.ecommerce.dto.api.PasseHistoricoXpResponse;
import com.paulo.ecommerce.model.GamificacaoAjuste;
import com.paulo.ecommerce.model.PasseXpHistorico;
import com.paulo.ecommerce.repository.GamificacaoAjusteRepository;
import com.paulo.ecommerce.repository.PasseXpHistoricoRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Ganhos de XP para o cliente: XP ganho e ajustes da loja (sem o motivo interno), do mais novo ao mais antigo. */
@Component
public class HistoricoXpPasse {
  private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("dd/MM HH:mm");
  /** Página completa: no máximo 90 dias por consulta e 300 registros. */
  static final int DIAS_MAXIMOS = 90;
  private final PasseXpHistoricoRepository registros;
  private final GamificacaoAjusteRepository ajustes;

  public HistoricoXpPasse(PasseXpHistoricoRepository registros, GamificacaoAjusteRepository ajustes) {
    this.registros = registros;
    this.ajustes = ajustes;
  }

  /** Os 10 mais recentes da temporada (página do passe). */
  public List<PasseHistoricoXpResponse> ultimos(Long usuarioId, Long temporadaId) {
    return juntar(registros.findTop10ByUsuarioIdAndTemporadaIdOrderByCriadoEmDesc(usuarioId, temporadaId),
        ajustes.findTop10ByUsuarioIdAndTemporadaIdAndTipoOrderByCriadoEmDesc(usuarioId, temporadaId, GamificacaoAjuste.Tipo.XP), 10);
  }

  /** Histórico completo entre dois dias (inclusive), de todas as temporadas. */
  public List<PasseHistoricoXpResponse> periodo(Long usuarioId, LocalDate de, LocalDate ate) {
    if (de == null || ate == null || ate.isBefore(de)) throw new IllegalArgumentException("Escolha um período válido.");
    if (de.plusDays(DIAS_MAXIMOS).isBefore(ate)) throw new IllegalArgumentException("Escolha um período de até " + DIAS_MAXIMOS + " dias.");
    var inicio = de.atStartOfDay();
    var fim = ate.plusDays(1).atStartOfDay().minusNanos(1);
    return juntar(registros.findTop300ByUsuarioIdAndCriadoEmBetweenOrderByCriadoEmDesc(usuarioId, inicio, fim),
        ajustes.findTop300ByUsuarioIdAndTipoAndCriadoEmBetweenOrderByCriadoEmDesc(usuarioId, GamificacaoAjuste.Tipo.XP, inicio, fim), 300);
  }

  private static List<PasseHistoricoXpResponse> juntar(List<PasseXpHistorico> ganhos, List<GamificacaoAjuste> feitos, int limite) {
    var itens = new ArrayList<Map.Entry<LocalDateTime, PasseHistoricoXpResponse>>();
    for (var item : ganhos) {
      var quando = item.getCriadoEm() == null ? LocalDateTime.MIN : item.getCriadoEm();
      String descricao = item.isEstornado() ? "Estornado: " + item.getDescricao()
          : (item.getXpEstornado() > 0 ? "Ajustado (-" + Pontos.formatar(item.getXpEstornado()) + " XP): " : "") + item.getDescricao();
      itens.add(Map.entry(quando, resposta(descricao, item.xpLiquido(), item.getCriadoEm())));
    }
    feitos.forEach(a -> itens.add(Map.entry(a.criadoEm, resposta("Ajuste da loja", a.quantidade, a.criadoEm))));
    return itens.stream().sorted(Map.Entry.<LocalDateTime, PasseHistoricoXpResponse>comparingByKey().reversed())
        .limit(limite).map(Map.Entry::getValue).toList();
  }

  private static PasseHistoricoXpResponse resposta(String descricao, int xp, LocalDateTime quando) {
    return new PasseHistoricoXpResponse(descricao, xp, quando == null ? "" : quando.format(DATE_TIME_FORMATTER),
        quando == null ? "" : quando.toLocalDate().toString(), quando != null && quando.toLocalDate().equals(LocalDate.now()));
  }
}
